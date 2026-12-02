package com.mcqapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.io.CategoryDto
import com.mcqapp.data.io.Importer
import com.mcqapp.data.io.McqFileDto
import com.mcqapp.data.io.OptionDto
import com.mcqapp.data.io.PaperDto
import com.mcqapp.data.io.QuestionDto
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.domain.parseContentElements
import com.mcqapp.domain.textContent
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A question's content hash deliberately ignores the answer key, so a bank
 * that corrects an answer under a new id was silently reported as a
 * duplicate. The Settings toggle decides whether the stored answer is
 * refreshed; it defaults to off so existing behaviour is unchanged.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateAnswersOnDuplicateTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun file(
        questionId: String,
        correct: List<String>,
        image: String? = null,
        explanation: String = ""
    ) = McqFileDto(
        version = 1,
        papers = listOf(
            PaperDto(
                id = "p1", title = "Paper",
                categories = listOf(
                    CategoryDto(
                        id = "c1", title = "Cat",
                        questions = listOf(
                            QuestionDto(
                                id = questionId,
                                text = "2 + 2?",
                                image = image,
                                options = listOf(
                                    OptionDto(id = "a", text = "3"),
                                    OptionDto(id = "b", text = "4")
                                ),
                                correctOptionIds = correct,
                                explanation = explanation
                            )
                        )
                    )
                )
            )
        )
    )

    /** A PNG larger than ImageDownscale's 1280 px cap, so import rewrites it. */
    private fun oversizedPngDataUri(): String {
        val bitmap = android.graphics.Bitmap.createBitmap(
            1400, 1400, android.graphics.Bitmap.Config.ARGB_8888
        )
        val out = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return com.mcqapp.data.io.ImageDownscale.encodeDataUri("image/png", out.toByteArray())
    }

    private fun taggedFile(questionId: String, correct: List<String>, tags: List<String>) =
        McqFileDto(
            version = 1,
            papers = listOf(
                PaperDto(
                    id = "p1", title = "Paper",
                    categories = listOf(
                        CategoryDto(
                            id = "c1", title = "Cat",
                            questions = listOf(
                                QuestionDto(
                                    id = questionId,
                                    text = "2 + 2?",
                                    options = listOf(
                                        OptionDto(id = "a", text = "3"),
                                        OptionDto(id = "b", text = "4")
                                    ),
                                    correctOptionIds = correct,
                                    tags = tags
                                )
                            )
                        )
                    )
                )
            )
        )

    /**
     * The duplicate-refresh path rewrites `tags` (and the answer key, and
     * marks...) wholesale, and `updateNonHashedFields` used to leave the
     * folded twin at the FIRST import's value: after re-importing a stored
     * `alpha` tag as `CAFÉ`, tag search `café` missed the row — the exact
     * veto the folded columns exist to remove — while `alpha` kept matching a
     * tag the row no longer has. The twin is rewritten in the same UPDATE,
     * folded in Kotlin by the caller like every other write path.
     */
    @Test
    fun theDuplicateRefreshPathRewritesTheFoldedTagTwin() = kotlinx.coroutines.runBlocking {
        Importer(db).import(taggedFile("q1", listOf("a"), tags = listOf("alpha")))
        val report = Importer(db, updateAnswersOnDuplicate = true)
            .import(taggedFile("q2", listOf("b"), tags = listOf("CAFÉ")))

        assertEquals("the refresh path must have run", 1, report.answersRefreshed)
        val q1 = db.questionDao().getById("q1")!!
        assertEquals("CAFÉ", q1.tags)
        assertEquals(
            "the folded twin must follow the rewritten tags",
            "café", q1.tagsFolded
        )
        assertTrue(
            "café must find the row through its refreshed tag; got "
                + db.questionDao().search("café", "café", 10, 0, 1, 1, 1, 1, 1, 1).map { it.question.id },
            db.questionDao().search("café", "café", 10, 0, 1, 1, 1, 1, 1, 1).any { it.question.id == "q1" }
        )
        assertFalse(
            "alpha must stop matching the tag the row no longer has; got "
                + db.questionDao().search("alpha", "alpha", 10, 0, 1, 1, 1, 1, 1, 1).map { it.question.id },
            db.questionDao().search("alpha", "alpha", 10, 0, 1, 1, 1, 1, 1, 1).any { it.question.id == "q1" }
        )
        // The exact-tag index has to be rebuilt from the same refreshed list:
        // it is what the Study/Test tag pickers and per-tag statistics read.
        // The old row is what this pins — a stale `alpha` kept offering the
        // picker a tag the question no longer has.
        assertEquals(
            "the index must be rewritten with the refreshed tag",
            listOf("CAFÉ"),
            db.questionTagDao().tagsForQuestions(listOf("q1")).map { it.tag }
        )
    }

    /**
     * The refresh path rewrites `tags`/`tagsFolded` and returns before
     * `replaceQuestionTags`, so a re-import that changed only a tag updated
     * the CSV and left the OLD row in `question_tags`: the tag disappeared
     * from the Study/Test pickers and from per-tag Statistics, while staying
     * in export, search and the editor. One operation, both surfaces.
     */
    @Test
    fun aTagOnlyReImportRebuildsTheTagIndex() = kotlinx.coroutines.runBlocking {
        Importer(db).import(taggedFile("q1", listOf("a"), tags = listOf("polity")))
        assertEquals(
            "the first import indexes the tag",
            listOf("polity"),
            db.questionTagDao().tagsForQuestions(listOf("q1")).map { it.tag }
        )

        // Same question id, same key, same text: only the tag moved.
        val report = Importer(db, updateAnswersOnDuplicate = true)
            .import(taggedFile("q2", listOf("a"), tags = listOf("economy")))
        assertEquals("the refresh path must have run", 1, report.answersRefreshed)

        val q1 = db.questionDao().getById("q1")!!
        assertEquals("economy", q1.tags)
        assertEquals("economy", q1.tagsFolded)
        val indexed = db.questionTagDao().tagsForQuestions(listOf("q1")).map { it.tag }
        assertEquals("the index follows the rewritten CSV", listOf("economy"), indexed)
        assertFalse(
            "the dropped tag must not stay in the index; got $indexed",
            indexed.contains("polity")
        )
    }

    /**
     * The same refresh writes `explanation`, so the back-search twins have to
     * move with it. Leaving them behind made a corrected answer visible but
     * unfindable: `backText` kept the old sentence forever.
     */
    @Test
    fun theDuplicateRefreshPathRewritesTheBackSearchText() = kotlinx.coroutines.runBlocking {
        Importer(db).import(file("q1", listOf("b"), explanation = "First answer."))
        val report = Importer(db, updateAnswersOnDuplicate = true)
            .import(file("q2", listOf("a"), explanation = "Second answer."))

        assertEquals("the refresh path must have run", 1, report.answersRefreshed)
        val q1 = db.questionDao().getById("q1")!!
        // `explanation` is the stored element JSON, not flat text.
        assertEquals(
            "Second answer.",
            q1.explanation.parseContentElements(Json { ignoreUnknownKeys = true }).textContent
        )
        assertEquals("Second answer.", q1.backText)
        assertEquals("second answer.", q1.backTextFolded)
        // The stem column is the question's own text and must not move.
        assertEquals("2 + 2?", q1.searchText)
        assertEquals("2 + 2?", q1.searchTextFolded)
    }

    @Test
    fun theDefaultImporterLeavesTheCorrectionAlone() = kotlinx.coroutines.runBlocking {
        Importer(db).import(file("q1", listOf("b")))
        // No flag: the constructor default must keep today's behaviour.
        Importer(db).import(file("q2", listOf("a")))

        assertEquals(listOf("b"), db.correctAnswerDao().getCorrectIds("q1"))
        assertEquals(1, db.questionDao().countQuestions())
    }

    @Test
    fun withTheToggleOffTheCorrectionIsStillSkipped() = kotlinx.coroutines.runBlocking {
        Importer(db).import(file("q1", listOf("b")))
        val report = Importer(db, updateAnswersOnDuplicate = false).import(file("q2", listOf("a")))

        assertEquals(0, report.answersRefreshed)
        assertEquals(1, report.duplicateQuestions)
        assertEquals(1, db.questionDao().countQuestions())
        // The original answer is untouched.
        assertEquals(listOf("b"), db.correctAnswerDao().getCorrectIds("q1"))
    }

    @Test
    fun withTheToggleOnTheStoredAnswerIsRefreshed() = kotlinx.coroutines.runBlocking {
        Importer(db).import(file("q1", listOf("b")))
        val report = Importer(db, updateAnswersOnDuplicate = true).import(file("q2", listOf("a")))

        val q1 = db.questionDao().getById("q1")!!
        println("DEBUG differ=" + com.mcqapp.data.io.ContentHash.nonHashedFieldsDiffer(q1, db.correctAnswerDao().getCorrectIds("q1").toSet(), file("q2", listOf("a")).papers[0].categories[0].questions[0]))
        assertEquals(1, report.answersRefreshed)
        assertEquals(listOf("a"), db.correctAnswerDao().getCorrectIds("q1"))
        // Refreshed, not duplicated.
        assertEquals(1, db.questionDao().countQuestions())
    }

    /**
     * On main both sides of the tag comparison were raw, so they matched and
     * this could not bite; it pins the pair of changes this fix makes. The
     * stored CSV is now normalised on every write, so the comparison must
     * normalise the incoming list the same way: join it raw and a file
     * carrying case variants ("Java", "java") reads as a CSV change on EVERY
     * re-import — no update, but it never reads as a duplicate either, and the
     * two write paths drift the moment one of them moves without the other.
     */
    @Test
    fun aFileWithCaseVariantsIsADuplicateOnEveryReimport() = kotlinx.coroutines.runBlocking {
        val file = taggedFile("q1", listOf("a"), tags = listOf("Java", "java"))
        val first = Importer(db).import(file)
        assertEquals(1, first.newQuestions)

        // The same file again: nothing changed, so it must be a duplicate.
        val again = Importer(db).import(file)
        assertEquals(1, again.duplicateQuestions)
        assertEquals("nothing changed, so nothing updated", 0, again.updatedQuestions)
        // The stored CSV is the normalised one, and the index still agrees.
        assertEquals("Java", db.questionDao().getById("q1")!!.tags)
        assertEquals(
            listOf("Java"),
            db.questionTagDao().tagsForQuestions(listOf("q1")).map { it.tag }
        )
    }

    @Test
    fun anUnchangedAnswerIsNotCountedAsARefresh() = kotlinx.coroutines.runBlocking {
        Importer(db).import(file("q1", listOf("b")))
        val report = Importer(db, updateAnswersOnDuplicate = true).import(file("q2", listOf("b")))

        assertEquals(0, report.answersRefreshed)
        assertEquals(1, db.questionDao().countQuestions())
    }

    @Test
    fun anOversizedImageDoesNotRefreshOnEveryReimport() = kotlinx.coroutines.runBlocking {
        val image = oversizedPngDataUri()
        Importer(db).import(file("q1", listOf("b"), image = image))
        // The row stores the downscaled picture, not the file's bytes: that
        // mismatch is what used to read as a permanent "non-hashed field".
        val stored = db.questionDao().getById("q1")!!
        assertNotEquals(image, stored.image)

        val report = Importer(db, updateAnswersOnDuplicate = true)
            .import(file("q1", listOf("b"), image = image))

        assertEquals(0, report.answersRefreshed)
        assertEquals(1, report.duplicateQuestions)
    }
}
