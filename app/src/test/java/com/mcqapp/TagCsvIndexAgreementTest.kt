package com.mcqapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.io.Importer
import com.mcqapp.data.io.LegacyParser
import com.mcqapp.data.io.McqFileDto
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.replaceQuestionTags
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

/**
 * `questions.tags` is the canonical CSV and `question_tags` is derived from
 * it, so every writer must cut the CSV from the same normalised list
 * ([com.mcqapp.domain.TagNormalizer.toCsv]) the index is built from. Three
 * paths wrote the caller's raw list instead, and each of them could store a
 * case-variant pair in the CSV while the index held one row: the two surfaces
 * then disagreed about how many tags the question has.
 *
 * The paths pinned here are the import write (every JSON/DOCX bank and the
 * Anki DTO, through `QuestionDto.toQuestionEntity`) and the editor save
 * (`QuestionStore.saveQuestion` — the tag field splits and trims but does not
 * case-dedupe, so typing "Java, java" reaches the store as two tags).
 *
 * Robolectric opens a real SQLite database, so this runs on x86_64 CI only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagCsvIndexAgreementTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: McqRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = McqRepository(db, context)
    }

    @After
    fun teardown() {
        db.close()
    }

    /** The stored CSV, its folded twin and the index's labels, in one triple. */
    private suspend fun storedTags(questionId: String): Triple<String, String, List<String>> {
        val row = db.questionDao().getById(questionId)!!
        return Triple(
            row.tags,
            row.tagsFolded,
            db.questionTagDao().tagsForQuestions(listOf(questionId)).map { it.tag }
        )
    }

    @Test
    fun anImportedTagListWithCaseVariantsStoresOneTag() = runBlocking {
        val json = """
        {
          "papers": [{
            "id": "p1", "title": "Paper",
            "categories": [{
              "id": "c1", "title": "Cat",
              "questions": [{
                "id": "q1", "text": "One?", "options": ["a", "b"],
                "correctOptionIds": ["a"], "tags": ["Java", "java"]
              }]
            }]
          }]
        }
        """.trimIndent()
        val file: McqFileDto = LegacyParser.parse(ByteArrayInputStream(json.toByteArray()))
        Importer(db).import(file)

        val (csv, folded, indexed) = storedTags("q1")
        assertEquals("Java", csv)
        assertEquals("java", folded)
        assertEquals(listOf("Java"), indexed)
    }

    @Test
    fun theEditorPathStoresCaseVariantsAsOneTag() = runBlocking {
        repository.ensurePaperAndCategory("p1", "Paper", "c1", "Cat")
        // What the editor's tag field yields for "Java, java": split on the
        // comma and trimmed, never case-deduped.
        repository.saveQuestion(
            Question(
                id = "q1",
                categoryId = "c1",
                elements = listOf(ContentElement.TextElement("One?")),
                options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
                correctOptionIds = setOf("a"),
                tags = listOf("Java", "java")
            )
        )

        val (csv, folded, indexed) = storedTags("q1")
        assertEquals("Java", csv)
        assertEquals("java", folded)
        assertEquals(listOf("Java"), indexed)
    }

    /**
     * A cross-category copy re-stores its clone's tags from the CSV it reads
     * back, so a row a pre-fix build left desynced — both spellings in the CSV,
     * one row in the index — would have propagated the desync into the clone.
     * The clone is written from the same normalised list as its index rows.
     */
    @Test
    fun aCopiedQuestionStoresItsTagsFromOneNormalisedList() = runBlocking {
        repository.ensurePaperAndCategory("p1", "Paper", "c1", "Cat")
        repository.saveQuestion(
            Question(
                id = "q1",
                categoryId = "c1",
                elements = listOf(ContentElement.TextElement("One?")),
                options = listOf(QuestionOption("a", "A"), QuestionOption("b", "B")),
                correctOptionIds = setOf("a"),
                tags = listOf("Java")
            )
        )
        // The pre-fix shape: the CSV holds both spellings, the index one row.
        val desynced = db.questionDao().getById("q1")!!
            .copy(tags = "Java,java", tagsFolded = "java,java")
        db.questionDao().upsert(desynced)
        db.questionTagDao().replaceQuestionTags("q1", listOf("Java", "java"))
        assertEquals("Java,java", storedTags("q1").first)

        val target = repository.addCategory("p1", "Other", null)
        repository.copyQuestionsToCategory(listOf("q1"), target)
        val cloneId = repository.getQuestionsForCategories(listOf(target)).single().id

        val (csv, folded, indexed) = storedTags(cloneId)
        assertEquals("Java", csv)
        assertEquals("java", folded)
        assertEquals(listOf("Java"), indexed)
    }
}
