package com.mcqapp.data.repository

import androidx.room.withTransaction
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.PassageEntity
import com.mcqapp.data.local.deleteByQuestionsChunked
import com.mcqapp.data.local.getByIdsChunked
import com.mcqapp.data.local.getForQuestionsChunked
import com.mcqapp.data.io.CardContent
import com.mcqapp.domain.Passage
import com.mcqapp.domain.Question
import com.mcqapp.util.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Passage CRUD: create, read, update, delete (guarded), reorder and
 * assign/unassign members. Split out of [McqRepository] like the other
 * collaborators so the facade stays a table of contents.
 *
 * Deleting a passage that still has members is refused: the caller
 * unassigns first, so no question ever
 * loses its context by surprise. This mirrors `deleteCategory`, which
 * reparents children rather than orphaning them.
 */
internal class PassageStore(
    private val db: AppDatabase,
    private val mapper: QuestionContentMapper,
    private val questionStore: QuestionStore
) {

    fun observePassages(): Flow<List<Passage>> =
        db.passageDao().observeAll().map { list -> list.map { mapper.toPassage(it) } }

    suspend fun getPassage(passageId: String): Passage? =
        db.passageDao().getById(passageId)?.let { mapper.toPassage(it) }

    suspend fun getPassagesByIds(ids: List<String>): List<Passage> {
        if (ids.isEmpty()) return emptyList()
        return db.passageDao().getByIdsChunked(ids).map { mapper.toPassage(it) }
    }

    suspend fun getPassagesForPaper(paperId: String): List<Passage> {
        val categoryIds = db.categoryDao().getByPaper(paperId).map { it.id }
        if (categoryIds.isEmpty()) return emptyList()
        val byCategory = categoryIds.flatMap { db.passageDao().getByCategory(it) }
        return byCategory.map { mapper.toPassage(it) }
    }

    /**
     * Creates or updates a passage. Returns the passage id; a blank incoming
     * id mints a fresh one. Members are only touched when the passage moves
     * to another category: every member follows it, and is renumbered into a
     * contiguous block (see [assignQuestions], [unassignAll] for explicit
     * membership changes).
     *
     * A member that follows the passage into another paper keeps its schedule
     * and history, re-keyed to the new paper (see
     * [QuestionStore.moveQuestionsToCategory]), so the repository wrapper
     * invalidates the calibration cache once this call returns.
     */
    suspend fun savePassage(passage: Passage): String {
        val id = passage.id.ifBlank {
            "passage-" + System.currentTimeMillis().toString(36) + "-" + (0..9999).random()
        }
        Logger.d("REPO", "savePassage(id=$id, category=${passage.categoryId}, title='${passage.title}')")
        db.withTransaction {
            val existing = db.passageDao().getById(id)
            // A new passage appends after its category's current tail: every
            // new passage used to take sortOrder 0, so the (now ordered)
            // management list interleaved them (consolidated_bugs.md C8).
            val sortOrder = existing?.sortOrder
                ?: passage.sortOrder.takeIf { it > 0 }
                ?: (db.passageDao().getMaxSortOrder(passage.categoryId) ?: -1) + 1
            val content = mapper.toEntity(passage.copy(id = id))
            val contentChanged = existing != null && CardContent.of(existing) != CardContent.of(content)
            db.passageDao().upsert(content.copy(sortOrder = sortOrder))
            if (contentChanged) {
                // Members learned the old body. The group is usually <10, so
                // resetting every one of them is cheaper than tracking which
                // member read which block.
                val members = db.passageDao().memberIds(id)
                if (members.isNotEmpty()) {
                    resetMemberSchedules(members)
                    Logger.i("REPO", "savePassage($id): content changed, reset ${members.size} card(s)")
                }
            }
            // A passage's members must live in its category (the group is
            // only meaningful together). Moving the passage to another
            // category therefore moves every member with it — otherwise they
            // keep pointing at a passage in a different category and the
            // group renders split in Browse and exports. The move only sets
            // categoryId, so each member is then re-placed after the group's
            // last member: without that, the members keep their old sortOrders,
            // collide with the target's existing questions, and Browse
            // interleaves the group with them — still split.
            if (existing != null && existing.categoryId != passage.categoryId) {
                val members = db.passageDao().memberIds(id)
                if (members.isNotEmpty()) {
                    questionStore.moveQuestionsToCategory(members, passage.categoryId)
                    // Sequential placement keeps a multi-member batch in
                    // order: each anchors after the last member, including
                    // those just placed (same as assignQuestions).
                    members.forEach { questionStore.placeWithGroup(it) }
                }
            }
        }
        return id
    }

    /** How many questions still point at the passage — the delete guard's number. */
    suspend fun memberCount(passageId: String): Int = db.passageDao().memberCount(passageId)

    suspend fun memberCounts(): Map<String, Int> = db.passageDao().memberCountsByPassage()

    /**
     * Deletes a passage, refusing while members remain. The caller shows the
     * member count so the user can unassign first.
     */
    suspend fun deletePassage(passageId: String): Boolean {
        val members = db.passageDao().memberCount(passageId)
        if (members > 0) {
            Logger.w("REPO", "deletePassage($passageId) refused: $members members remain")
            return false
        }
        db.passageDao().deleteById(passageId)
        Logger.i("REPO", "deletePassage($passageId) deleted")
        return true
    }

    /**
     * Assigns questions to a passage. A group can only occur together when
     * its members share a category, so an assignee from another category is
     * moved into the passage's category first (the same semantics as the
     * bulk "move to category"), then placed right after the group's last
     * member.
     *
     * An assignee that crosses a paper boundary has its card and `review_log`
     * rows re-keyed to the new paper (or, on a destination-card collision, has
     * its source history dropped), so the repository wrapper invalidates the
     * calibration cache once this call returns.
     */
    suspend fun assignQuestions(questionIds: Collection<String>, passageId: String) {
        if (questionIds.isEmpty()) return
        // One transaction: the assignment, the category move and the
        // placement all land together or not at all. Room's withTransaction
        // nests, so the inner move/place helpers reuse their own transactions
        // safely.
        db.withTransaction {
            val passage = db.passageDao().getById(passageId)
            // A member that changes passage learned its content under another
            // context; its schedule is dropped like any other content change.
            val before = db.questionDao().getByIdsChunked(questionIds.toList()).associateBy { it.id }
            questionIds.forEach { db.passageDao().assignToMember(it, passageId) }
            questionIds.forEach { refreshContentHash(it) }
            val moved = before.values.filter { it.passageId != passageId }.map { it.id }
            if (moved.isNotEmpty()) {
                // The passage is part of the card's content hash, so the state
                // needs the new hash — but the learner's suspend/bury flags
                // must survive a context change, exactly like any other edit.
                val newHashes = freshMemberHashes(moved)
                resetMemberSchedules(moved) { newHashes[it] }
            }
            // Category first, placement second: placeWithGroup anchors within
            // the (new) category, so it must already be the passage's.
            if (passage != null) {
                questionIds.forEach { id ->
                    val member = db.questionDao().getById(id) ?: return@forEach
                    if (member.categoryId != passage.categoryId) {
                        questionStore.moveQuestionsToCategory(setOf(id), passage.categoryId)
                    }
                }
            }
            // Sequential placement keeps a multi-question batch in order too —
            // each one anchors after the last member, including those just
            // placed.
            questionIds.forEach { questionStore.placeWithGroup(it) }
        }
        Logger.i("REPO", "assignQuestions(${questionIds.size} ids -> $passageId)")
    }

    /** Clears passage membership, making the questions standalone again. */
    suspend fun unassignQuestions(questionIds: Collection<String>) {
        if (questionIds.isEmpty()) return
        db.withTransaction {
            val before = db.questionDao().getByIdsChunked(questionIds.toList())
            questionIds.forEach { db.passageDao().assignToMember(it, null) }
            questionIds.forEach { refreshContentHash(it) }
            val moved = before.filter { it.passageId != null }.map { it.id }
            if (moved.isNotEmpty()) {
                // Leaving the passage changes the card's content hash too, so
                // this is the same content reset as an assign — with the same
                // promise that a suspend or a bury is the learner's decision
                // and survives it (G07).
                val newHashes = freshMemberHashes(moved)
                resetMemberSchedules(moved) { newHashes[it] }
            }
        }
        Logger.i("REPO", "unassignQuestions(${questionIds.size} ids)")
    }

    /**
     * Recomputes a question's stored contentHash after its passageId changed.
     * The importer's dedup and `isSameContentAsAnyStored` read this column,
     * so a stale hash would make a re-import of the same question look
     * changed (or the reverse). Same formula the study layer seeds from, so
     * the reset decision stays in sync (D6).
     */
    private suspend fun refreshContentHash(questionId: String) {
        val entity = db.questionDao().getById(questionId) ?: return
        val domain = mapper.toDomain(entity)
        db.questionDao().updateContentHash(questionId, mapper.contentHashOf(domain))
    }

    /**
     * Content hash every moved member now carries, read from the rows whose
     * [refreshContentHash] already updated them after the passageId change.
     * One snapshot for the whole group, so assign and unassign hand the exact
     * same hashes to the flag-preserving reset.
     */
    private suspend fun freshMemberHashes(memberIds: Collection<String>): Map<String, String?> =
        memberIds.associateWith { id ->
            db.questionDao().getById(id)?.let { mapper.contentHashOf(mapper.toDomain(it)) }
        }

    /**
     * Resets the schedule of cards whose prompt changed. The row is dropped —
     * absent is what "new" means everywhere else — except for the learner's own
     * hide flags, which are re-created as a flag-only row: deleting it silently
     * un-suspended or un-buried the card and removed it from the unsuspend list.
     * [newHash] may supply the card's new content hash; null keeps the stored
     * one (a passage-body edit does not change a member's own hash).
     */
    private suspend fun resetMemberSchedules(
        memberIds: Collection<String>,
        newHash: (String) -> String? = { null }
    ) {
        val hidden = db.cardStateDao().getForQuestionsChunked(memberIds.toList())
            .filter { it.suspended || it.buriedUntil != null }
        db.cardStateDao().deleteByQuestionsChunked(memberIds)
        hidden.forEach { state ->
            val hash = newHash(state.questionId) ?: state.contentHash
            db.cardStateDao().upsert(state.resetForNewContent(hash))
        }
    }

    /** Detaches every member of a passage (used before a guarded delete). */
    suspend fun unassignAll(passageId: String) {
        val members = db.passageDao().memberIds(passageId)
        unassignQuestions(members)
    }

    /** Moves a passage up/down among same-category siblings. */
    suspend fun movePassage(passageId: String, delta: Int): Boolean {
        return db.withTransaction {
            val passage = db.passageDao().getById(passageId) ?: return@withTransaction false
            val siblings = db.passageDao().getByCategory(passage.categoryId)
            val fromIndex = siblings.indexOfFirst { it.id == passageId }
            if (fromIndex < 0) return@withTransaction false
            val target = (fromIndex + delta).coerceIn(siblings.indices)
            if (target == fromIndex) return@withTransaction false
            val order = com.mcqapp.domain.Reorder.normalizedOrder(
                siblings.map { it.id }, fromIndex, delta
            )
            order.forEach { (id, sortOrder) -> db.passageDao().updateSortOrder(id, sortOrder) }
            Logger.i("REPO", "movePassage($passageId by $delta)")
            true
        }
    }

    /**
     * Groups the given questions by their passage, blocks in passage
     * sortOrder. The repository exposes it as [McqRepository.buildPassageBlocks]
     * — the only production caller — with the rest under test.
     */
    suspend fun buildBlocks(questions: List<Question>): List<PassageBlock> {
        val passageIds = questions.mapNotNull { it.passageId }.distinct()
        if (passageIds.isEmpty()) return emptyList()
        val passages = getPassagesByIds(passageIds).associateBy { it.id }
        return questions
            .filter { it.passageId != null && it.passageId in passages }
            .groupBy { it.passageId!! }
            .map { (passageId, members) -> PassageBlock(passages.getValue(passageId), members) }
            .sortedBy { it.passage.sortOrder }
    }
}

/** A card whose study schedule an assign/unassign would reset, and its preview. */
data class ResetCard(val id: String, val preview: String)

/**
 * The subset of [questionIds] that already have a study schedule. The bulk
 * passage actions reset those cards, so the confirmation can name exactly which
 * ones before the write rather than saying "some cards" (single disclosure).
 */
internal suspend fun McqRepository.cardsWithSchedule(questionIds: Collection<String>): List<ResetCard> {
    if (questionIds.isEmpty()) return emptyList()
    val db = db()
    val scheduled = db.cardStateDao().getForQuestionsChunked(questionIds.toList())
        .map { it.questionId }.toHashSet()
    if (scheduled.isEmpty()) return emptyList()
    return db.questionDao().getByIdsChunked(scheduled.toList()).map { entity ->
        ResetCard(entity.id, entity.searchText.take(40))
    }.sortedBy { it.preview }
}

/** A passage together with the questions that share it, in session order. */
data class PassageBlock(
    val passage: Passage,
    val questions: List<Question>
)
