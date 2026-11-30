package com.mcqapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.Passage
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.ReviewGrade
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Passage CRUD through the real repository (steps 1-2): guarded delete (D5),
 * member assignment and the card reset on reassignment (D6 — accepted
 * behaviour, pinned here so a change to it is a conscious one).
 * Robolectric needs a real SQLite driver, so this runs on x86_64 CI only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PassageRepositoryTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: McqRepository

    @Before
    fun setup() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = McqRepository(db, context)
        repository.ensurePaperAndCategory("p1", "Paper", "c1", "Cat")
        repository.saveQuestion(question("q1"))
        repository.saveQuestion(question("q2"))
        repository.saveQuestion(question("q3"))
    }

    @After
    fun teardown() {
        db.close()
    }

    private fun question(id: String) = Question(
        id = id,
        categoryId = "c1",
        text = "Q $id",
        options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
        correctOptionIds = setOf("a")
    )

    @Test
    fun saveAssignAndReadBack() = runBlocking {
        val pid = repository.savePassage(
            Passage(id = "", categoryId = "c1", title = "P", elements = emptyList())
        )
        repository.assignQuestionsToPassage(listOf("q1", "q2"), pid)
        assertEquals(pid, db.questionDao().getById("q1")!!.passageId)
        assertEquals(pid, db.questionDao().getById("q2")!!.passageId)
        assertEquals(null, db.questionDao().getById("q3")!!.passageId)
        assertEquals(2, repository.passageMemberCount(pid))
        val blocks = repository.buildPassageBlocks(repository.getQuestionsForPaper("p1"))
        assertEquals(1, blocks.size)
        assertEquals(listOf("q1", "q2"), blocks.single().questions.map { it.id })
    }

    // ---- contiguity: members occur together (Browse, tests, exports) ----

    private fun orderOf(vararg ids: String): List<String> = runBlocking {
        repository.getQuestionsForPaper("p1").filter { it.id in ids }.map { it.id }
    }

    @Test
    fun assigningALateQuestionMovesItNextToTheGroup() = runBlocking {
        val pid = repository.savePassage(Passage(id = "", categoryId = "c1", title = "P"))
        // q1 and q3 form the group (q3 moves up next to q1); q2 sits after
        // it. Assigning q2 must place it with its group, not leave it behind.
        repository.assignQuestionsToPassage(listOf("q1", "q3"), pid)
        repository.assignQuestionsToPassage(listOf("q2"), pid)
        assertEquals(listOf("q1", "q3", "q2"), orderOf("q1", "q2", "q3"))
        // And the block built for test sessions is one whole group.
        val blocks = repository.buildPassageBlocks(repository.getQuestionsForPaper("p1"))
        assertEquals(1, blocks.size)
    }

    @Test
    fun savingANewMemberPlacesItAfterTheLastMember() = runBlocking {
        val pid = repository.savePassage(Passage(id = "", categoryId = "c1", title = "P"))
        repository.assignQuestionsToPassage(listOf("q2"), pid)
        // A brand-new question saved with a passage (the editor flow) would
        // otherwise land at the end of the category, far from its group.
        repository.saveQuestion(question("q9").copy(passageId = pid))
        assertEquals(listOf("q1", "q2", "q9", "q3"), orderOf("q1", "q2", "q3", "q9"))
        val blocks = repository.buildPassageBlocks(repository.getQuestionsForPaper("p1"))
        assertEquals(listOf("q2", "q9"), blocks[0].questions.map { it.id })
    }

    @Test
    fun renumberQuestionsRewritesTheCategoryOrder() = runBlocking {
        assertTrue(repository.renumberQuestions("c1", listOf("q3", "q1", "q2")))
        assertEquals(listOf("q3", "q1", "q2"), orderOf("q1", "q2", "q3"))
        // A mismatched id set is refused rather than half-applied.
        assertFalse(repository.renumberQuestions("c1", listOf("q1", "q2", "nope")))
        assertEquals(listOf("q3", "q1", "q2"), orderOf("q1", "q2", "q3"))
    }


    // ---- members share the passage's category, so groups occur together ----

    @Test
    fun assigningAMemberFromAnotherCategoryMovesItIntoThePassagesCategory() = runBlocking {
        val c2 = repository.addCategory("p1", "Other", parentId = null)
        repository.saveQuestion(question("q9").copy(categoryId = c2))
        val pid = repository.savePassage(Passage(id = "", categoryId = "c1", title = "P"))
        repository.assignQuestionsToPassage(listOf("q1", "q9"), pid)
        // q9 came from another category: membership moves it into the
        // passage's, or the group could never sit together in Browse.
        val row = db.questionDao().getById("q9")!!
        assertEquals("c1", row.categoryId)
        assertEquals(pid, row.passageId)
        // And it lands with its group, not at the category's end.
        assertEquals(listOf("q1", "q9"), orderOf("q1", "q9"))
        val blocks = repository.buildPassageBlocks(repository.getQuestionsForPaper("p1"))
        assertEquals(1, blocks.size)
    }

    @Test
    fun movingAPassageToAnotherCategoryMovesItsMembers() = runBlocking {
        val c2 = repository.addCategory("p1", "Other", parentId = null)
        // The target already holds a question: without renumbering, the moved
        // members keep their old sortOrders, collide with q8, and Browse
        // interleaves the group with it — still split.
        repository.saveQuestion(question("q8").copy(categoryId = c2))
        val pid = repository.savePassage(Passage(id = "", categoryId = "c1", title = "P"))
        repository.assignQuestionsToPassage(listOf("q1", "q2"), pid)
        // Editing the passage's category must carry its members, or they keep
        // pointing at a passage that no longer lives in their category and the
        // group renders split in Browse and exports.
        repository.savePassage(Passage(id = pid, categoryId = c2, title = "P"))
        assertEquals(c2, db.questionDao().getById("q1")!!.categoryId)
        assertEquals(c2, db.questionDao().getById("q2")!!.categoryId)
        // The group stays together AND contiguous: the members land after the
        // target's existing question, not interleaved with it.
        assertEquals(listOf("q8", "q1", "q2"), orderOf("q8", "q1", "q2"))
        val blocks = repository.buildPassageBlocks(repository.getQuestionsForPaper("p1"))
        assertEquals(1, blocks.size)
    }

    @Test
    fun savingANewMemberFromAnotherCategoryLandsInThePassagesCategory() = runBlocking {
        val c2 = repository.addCategory("p1", "Other", parentId = null)
        val pid = repository.savePassage(Passage(id = "", categoryId = "c1", title = "P"))
        repository.assignQuestionsToPassage(listOf("q2"), pid)
        // A new question saved (editor flow) with a passage that lives in
        // another category: the row joins the passage's category.
        repository.saveQuestion(question("q9").copy(categoryId = c2, passageId = pid))
        val row = db.questionDao().getById("q9")!!
        assertEquals("c1", row.categoryId)
        assertEquals(listOf("q2", "q9"), orderOf("q2", "q9"))
    }

    @Test
    fun importingScatteredMembersFoldsThemIntoThePassagesCategory() = runBlocking {
        val json = """
            {"passages":[{"id":"px","title":"P",
              "elements":[{"type":"text","content":"body"}],"categoryId":"gc1"}],
             "papers":[{"id":"p9","title":"Folded","categories":[
               {"id":"gc1","title":"One","questions":[
                 {"id":"f1","text":"A","options":[{"id":"a","text":"x"},{"id":"b","text":"y"}],
                  "correctOptionIds":["a"],"passageId":"px"}]},
               {"id":"gc2","title":"Two","questions":[
                 {"id":"f2","text":"B","options":[{"id":"a","text":"x"},{"id":"b","text":"y"}],
                  "correctOptionIds":["a"],"passageId":"px"}]}]}]}
        """.trimIndent()
        val file = com.mcqapp.data.io.LegacyParser.parse(json)
        com.mcqapp.data.io.Importer(db, repository.updateAnswersOnDuplicate().first()).import(file)
        val stray = db.questionDao().getById("f2")!!
        assertEquals("the member written into gc2 must fold into the passage's category",
            "gc1", stray.categoryId)
        // The folded member sits with its group, after the in-place member.
        val members = db.questionDao().getMembersByPassage("px")
        assertEquals(listOf("f1", "f2"), members.map { it.id })
    }

    @Test
    fun passageMembersListFollowsCategoryOrder() = runBlocking {
        val pid = repository.savePassage(Passage(id = "", categoryId = "c1", title = "P"))
        // q3 joins the group first, q1 is placed after it: the members list
        // mirrors the category order the placement produced.
        repository.assignQuestionsToPassage(listOf("q3", "q1"), pid)
        assertEquals(listOf("q3", "q1"), repository.getPassageMembers(pid).map { it.id })
    }

    @Test
    fun deletingAPassageWithMembersIsRefused() = runBlocking {
        val pid = repository.savePassage(Passage(id = "", categoryId = "c1", title = "P"))
        repository.assignQuestionsToPassage(listOf("q1"), pid)
        assertFalse(repository.deletePassage(pid))
        assertNotNull(repository.getPassage(pid))
        // After unassigning, the delete goes through.
        repository.unassignAllFromPassage(pid)
        assertTrue(repository.deletePassage(pid))
        assertEquals(null, repository.getPassage(pid))
    }

    @Test
    fun reassigningAPassageResetsTheCardHash() = runBlocking {
        val pid = repository.savePassage(Passage(id = "", categoryId = "c1", title = "P"))
        repository.assignQuestionsToPassage(listOf("q1"), pid)
        val hashAtP = db.questionDao().getById("q1")!!.contentHash
        // The card is studied while it sits in the passage, so its schedule
        // stores the hash that includes the passage. Studying it is what gives
        // the card a schedule to reset: reading the counts no longer writes one,
        // because a badge read must not seed a row per question of the paper.
        repository.recordStudyReview("p1", "q1", ReviewGrade.GOOD, now = 1000L)
        assertEquals(hashAtP, db.cardStateDao().get("p1", "q1")!!.contentHash)
        // Unassign: the stored hash no longer matches and, because the card's
        // context changed, its schedule row is removed at once.
        repository.unassignQuestionsFromPassage(listOf("q1"))
        assertEquals(null, db.questionDao().getById("q1")!!.passageId)
        assertTrue(db.questionDao().getById("q1")!!.contentHash != hashAtP)
        assertEquals(null, db.cardStateDao().get("p1", "q1"))
        repository.getStudyQueue("p1")
        assertEquals("a reset card is indistinguishable from an unstudied one",
            null, db.cardStateDao().get("p1", "q1"))
    }

    @Test
    fun unassigningMembersKeepsHideFlagsButDropsTheirSchedules() = runBlocking {
        val pid = repository.savePassage(
            Passage(id = "", categoryId = "c1", title = "P")
        )
        repository.assignQuestionsToPassage(listOf("q1", "q2", "q3"), pid)
        listOf("q1", "q2", "q3").forEach {
            repository.recordStudyReview("p1", it, ReviewGrade.GOOD, now = 1000L)
        }
        val hashAtP = db.questionDao().getHashById("q1")
        val hidden = com.mcqapp.data.repository.SuspendStore(db)
        hidden.suspend("p1", "q1")
        hidden.bury("p1", "q2", 9_999L)
        assertTrue(db.cardStateDao().get("p1", "q1")!!.reps > 0)

        repository.unassignQuestionsFromPassage(listOf("q1", "q2", "q3"))

        val q1 = db.cardStateDao().get("p1", "q1")
        val q2 = db.cardStateDao().get("p1", "q2")
        assertNotNull("suspend survives unassign", q1)
        assertNotNull("bury survives unassign", q2)
        assertTrue(q1!!.suspended)
        assertEquals(9_999L, q2!!.buriedUntil)
        for (state in listOf(q1, q2)) {
            assertEquals(com.mcqapp.domain.CardStateKind.NEW, state.cardState)
            assertEquals(0, state.reps)
            assertEquals(0L, state.dueAt)
            assertEquals(0.0, state.stability, 0.0)
            assertEquals(
                "the flag-only row carries the standalone hash",
                db.questionDao().getHashById(state.questionId),
                state.contentHash
            )
        }
        // The reset still happens: a member with no hide flag loses its whole
        // row, and the hash of a member that left the passage changes.
        assertEquals(null, db.cardStateDao().get("p1", "q3"))
        assertTrue("unassign changed the content hash", db.questionDao().getHashById("q1") != hashAtP)
    }

    @Test
    fun editingAPassageBodyResetsEveryMemberCard() = runBlocking {
        val pid = repository.savePassage(
            Passage(
                id = "",
                categoryId = "c1",
                title = "P",
                elements = listOf(com.mcqapp.domain.ContentElement.TextElement("Body"))
            )
        )
        repository.assignQuestionsToPassage(listOf("q1", "q2"), pid)
        repository.recordStudyReview("p1", "q1", ReviewGrade.GOOD, now = 1000L)
        repository.recordStudyReview("p1", "q2", ReviewGrade.GOOD, now = 1000L)
        // The learner's own hide decisions are not grades: they must survive
        // the content reset, or the card quietly reappears in Study.
        com.mcqapp.data.repository.SuspendStore(db).suspend("p1", "q1")
        com.mcqapp.data.repository.SuspendStore(db).bury("p1", "q2", 9_999L)
        assertNotNull(db.cardStateDao().get("p1", "q1"))
        assertNotNull(db.cardStateDao().get("p1", "q2"))

        repository.savePassage(
            Passage(
                id = pid,
                categoryId = "c1",
                title = "P",
                elements = listOf(com.mcqapp.domain.ContentElement.TextElement("Changed body"))
            )
        )

        // Both members learned the old body; one edit clears both schedules to
        // NEW, and the review log stays. The flags stay too.
        val q1State = db.cardStateDao().get("p1", "q1")!!
        val q2State = db.cardStateDao().get("p1", "q2")!!
        assertEquals(com.mcqapp.domain.CardStateKind.NEW, q1State.cardState)
        assertEquals(com.mcqapp.domain.CardStateKind.NEW, q2State.cardState)
        assertEquals(0, q1State.reps)
        assertEquals(0, q2State.reps)
        assertTrue("a suspended card must stay suspended", q1State.suspended)
        assertEquals("a buried card keeps its deadline", 9_999L, q2State.buriedUntil)
        assertEquals(1, db.reviewLogDao().historyForQuestion("q1").size)
    }

    @Test
    fun aCategoryOnlySaveKeepsEveryMemberSchedule() = runBlocking {
        val c2 = repository.addCategory("p1", "Other", parentId = null)
        val elements = listOf(com.mcqapp.domain.ContentElement.TextElement("Body"))
        val pid = repository.savePassage(
            Passage(id = "", categoryId = "c1", title = "P", elements = elements)
        )
        repository.assignQuestionsToPassage(listOf("q1"), pid)
        repository.recordStudyReview("p1", "q1", ReviewGrade.GOOD, now = 1000L)
        val before = db.cardStateDao().get("p1", "q1")!!
        assertTrue(before.reps > 0)

        // Moving the passage (and its members) to another category keeps the
        // content identical, so the schedule must survive.
        repository.savePassage(
            Passage(id = pid, categoryId = c2, title = "P", elements = elements)
        )

        val after = db.cardStateDao().get("p1", "q1")
        assertNotNull("a category-only save must not delete the schedule", after)
        assertEquals(before.reps, after!!.reps)
        assertEquals(before.stability, after.stability, 0.0)
        assertEquals(c2, db.questionDao().getById("q1")!!.categoryId)
    }

    @Test
    fun aContentSaveStillResetsTheMemberSchedule() = runBlocking {
        val pid = repository.savePassage(
            Passage(
                id = "",
                categoryId = "c1",
                title = "P",
                elements = listOf(com.mcqapp.domain.ContentElement.TextElement("Body"))
            )
        )
        repository.assignQuestionsToPassage(listOf("q1"), pid)
        repository.recordStudyReview("p1", "q1", ReviewGrade.GOOD, now = 1000L)
        assertNotNull(db.cardStateDao().get("p1", "q1"))

        repository.savePassage(
            Passage(
                id = pid,
                categoryId = "c1",
                title = "P",
                elements = listOf(com.mcqapp.domain.ContentElement.TextElement("Changed body"))
            )
        )

        assertEquals("a content edit still resets the card", null, db.cardStateDao().get("p1", "q1"))
    }

    @Test
    fun renamingAPassageResetsEveryMemberCard() = runBlocking {
        val pid = repository.savePassage(
            Passage(
                id = "",
                categoryId = "c1",
                title = "First title",
                elements = listOf(com.mcqapp.domain.ContentElement.TextElement("Body"))
            )
        )
        repository.assignQuestionsToPassage(listOf("q1"), pid)
        repository.recordStudyReview("p1", "q1", ReviewGrade.GOOD, now = 1000L)

        repository.savePassage(
            Passage(
                id = pid,
                categoryId = "c1",
                title = "Second title",
                elements = listOf(com.mcqapp.domain.ContentElement.TextElement("Body"))
            )
        )

        // The schedule is dropped (absent means NEW), so only a hidden card
        // needs a flag-only row to keep its suspend/bury.
        assertEquals(null, db.cardStateDao().get("p1", "q1"))
    }

    @Test
    fun categoryDeleteCascadesItsPassages() = runBlocking {
        val pid = repository.savePassage(Passage(id = "", categoryId = "c1", title = "P"))
        assertNotNull(repository.getPassage(pid))
        db.categoryDao().deleteById("c1")
        assertEquals(null, repository.getPassage(pid))
    }

    @Test
    fun movePassageReordersSiblings() = runBlocking {
        val first = repository.savePassage(Passage(id = "", categoryId = "c1", title = "First"))
        val second = repository.savePassage(Passage(id = "", categoryId = "c1", title = "Second"))
        val list1 = repository.getPassagesForPaper("p1").map { it.id }
        assertEquals(listOf(first, second), list1)
        assertTrue(repository.movePassage(second, -1))
        assertEquals(listOf(second, first), repository.getPassagesForPaper("p1").map { it.id })
    }

    @Test
    fun globalSearchFindsAMemberThroughItsPassageText() = runBlocking {
        val pid = repository.savePassage(
            Passage(
                id = "",
                categoryId = "c1",
                title = "The water cycle",
                elements = listOf(com.mcqapp.domain.ContentElement.TextElement("Rain fills rivers."))
            )
        )
        repository.assignQuestionsToPassage(listOf("q1"), pid)
        // The query exists only in the passage body; the question must surface.
        val hits = repository.searchGlobal("fills rivers")
        assertEquals(listOf("q1"), hits.map { it.question.id })
        // The title matches too.
        assertEquals(listOf("q1"), repository.searchGlobal("water cycle").map { it.question.id })
        // A phrase straddling the title-to-body boundary matches the stored
        // column's single-space join (consolidated_bugs.md B1).
        assertEquals(listOf("q1"), repository.searchGlobal("cycle rain").map { it.question.id })
        // Standalone questions stay findable; nothing false-matches.
        assertTrue(repository.searchGlobal("Q q2").map { it.question.id }.contains("q2"))
        assertTrue(repository.searchGlobal("fills rivers").none { it.question.id == "q2" })
    }
}
