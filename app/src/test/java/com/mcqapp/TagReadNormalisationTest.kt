package com.mcqapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.io.Exporter
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.data.local.PaperEntity
import com.mcqapp.data.local.QuestionEntity
import com.mcqapp.data.repository.QuestionContentMapper
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The tag read paths. Every writer now normalises through
 * [com.mcqapp.domain.TagNormalizer], so a fresh CSV is already trimmed, folded
 * and deduped; a row an older build left behind is not. "Java,java" in
 * `questions.tags` with one `question_tags` row was the exact pre-fix shape,
 * and the read paths split that CSV raw — `entity.tags.split(",")` — so the
 * editor showed two tags, the chips counted two and the export wrote two for
 * the one tag the index and the SQL filters knew about, until the next save.
 *
 * Both readers (`QuestionContentMapper.toDomain`/`toDomainBulk` and the
 * `Exporter`'s DTO mapping) now go through the same normaliser, so a legacy
 * row reads back as the single tag it is before anything saves.
 *
 * Robolectric opens a real SQLite database, so this runs on x86_64 CI only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagReadNormalisationTest {

    private lateinit var db: AppDatabase

    /** What a pre-fix build stored: both spellings in the CSV, blank entries and all. */
    private val legacyCsv = "Java,  java , ,Java"

    @Before
    fun createAndSeed() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db.paperDao().insertIgnore(PaperEntity(id = "p1", title = "Paper"))
        db.categoryDao().upsert(CategoryEntity(id = "c1", paperId = "p1", title = "Cat"))
        // Written straight through the DAO, bypassing the normalising writers,
        // so this is what the read paths really receive from an old row.
        db.questionDao().upsert(
            QuestionEntity(
                id = "q1",
                categoryId = "c1",
                text = """[{"type":"text","content":"One?"}]""",
                searchText = "One?",
                searchTextFolded = "one?",
                explanation = """[{"type":"text","content":"Because."}]""",
                tags = legacyCsv,
                tagsFolded = legacyCsv.lowercase(),
                marks = 1.0,
                contentHash = "hash-q1"
            )
        )
    }

    @After
    fun close() {
        db.close()
    }

    @Test
    fun theSingleRowMapperReadsALegacyCaseVariantCsvAsOneTag() = runBlocking {
        val loaded = QuestionContentMapper(db).toDomain(db.questionDao().getById("q1")!!)
        // The raw split returned three: "Java", "java", "Java".
        assertEquals(listOf("Java"), loaded.tags)
    }

    @Test
    fun theBulkMapperReadsALegacyCaseVariantCsvAsOneTag() = runBlocking {
        val loaded = QuestionContentMapper(db)
            .toDomainBulk(listOf(db.questionDao().getById("q1")!!))
        assertEquals(1, loaded.size)
        assertEquals(listOf("Java"), loaded.single().tags)
    }

    @Test
    fun theExporterWritesALegacyCaseVariantCsvAsOneTag() = runBlocking {
        val dto = Exporter(db).exportAllDto(withScheduling = false)
        val question = dto.papers.single().categories.single().questions.single()
        // The raw split exported three tags for the one the row indexes.
        assertEquals(listOf("Java"), question.tags)
    }
}