package com.mcqapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.export.ExportFormat
import com.mcqapp.data.export.PaperExporter
import com.mcqapp.data.export.PaperJsonWriter
import com.mcqapp.data.export.PaperStream
import com.mcqapp.data.io.SelectionExport
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.CardStateEntity
import com.mcqapp.data.local.CategoryEntity
import com.mcqapp.data.local.PaperEntity
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.CardStateKind
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * G06 regression for Browse's ticked-question export. Both Browse call sites
 * (the SAF save and the share handoff) hand a built DTO to
 * [PaperExporter.exportDto]. That path used to render without a scheduling
 * loader, so `AnkiPackageWriter` saw no schedule and wrote every studied card
 * as NEW_CARD — while the same question exported from Library carried its
 * FSRS-derived schedule. This test compares the two packages' real `cards`
 * rows; it fails on the old DTO path (zero reviewed rows against two).
 *
 * CI-only: opens a real SQLite database, which Robolectric cannot do on this
 * ARM64 host. It still has to compile here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BrowseSelectionAnkiScheduleTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: McqRepository

    @get:Rule
    val settingsReset = SettingsResetRule()

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = McqRepository(db, context)
        repository.resetSchedulerConfig()

        db.paperDao().insertIgnore(PaperEntity(id = "p1", title = "Selection"))
        repository.ensurePaperAndCategory("p1", "Selection", "c1", "First")
        db.categoryDao().upsert(
            CategoryEntity(id = "c2", paperId = "p1", title = "Second", parentId = null, sortOrder = 1)
        )
        question("q1", "c1")
        question("q2", "c2")
        // Deliberately unstudied: Library's whole-paper export has this extra
        // card, but it must never appear among the reviewed rows.
        question("q3", "c1")

        val now = System.currentTimeMillis()
        // Reps and dueAt make these studied rows pass the loader's own filter;
        // a REVIEW kind gives a day-based Anki due that is stable across the two
        // exports (unlike a learning card's timestamp due).
        listOf("q1", "q2").forEach { id ->
            db.cardStateDao().upsert(
                CardStateEntity(
                    paperId = "p1",
                    questionId = id,
                    ease = 2.6,
                    intervalDays = 5,
                    dueAt = now + 5 * 86_400_000L,
                    reps = 7,
                    lapses = 1,
                    leech = false,
                    lastReviewedAt = now,
                    contentHash = "hash-$id",
                    difficulty = 5.0,
                    stability = 9.0,
                    cardState = CardStateKind.REVIEW
                )
            )
        }
    }

    @After
    fun tearDown() = runBlocking {
        repository.resetSchedulerConfig()
        db.close()
    }

    @Test
    fun selectedStudiedQuestionsExportTheSameAnkiScheduleAsLibrary() = runBlocking {
        val dto = selectionDto()
        val fromBrowse = reviewRows(dtoApkg(dto))
        val fromLibrary = reviewRows(paperApkg())

        assertEquals("the two studied questions keep their cards", 2, fromBrowse.size)
        assertEquals(
            "Browse's selection and Library's paper write the same schedule rows",
            fromLibrary.sorted(),
            fromBrowse.sorted()
        )
        assertTrue(
            "the exported rows are reviewed cards, not new ones: $fromBrowse",
            fromBrowse.all { "type=2 queue=2" in it }
        )
        assertTrue(
            "the real FSRS-derived stats are carried, not defaults: $fromBrowse",
            fromBrowse.all { "factor=2600 reps=7 lapses=1" in it }
        )
    }

    @Test
    fun dtoJsonExportStillOmitsScheduling() = runBlocking {
        // The scheduling loader is consulted by the Anki writer alone; a plain
        // JSON export of the very same DTO must stay byte-faithful to storage.
        val dto = selectionDto()
        val sink = ByteArrayOutputStream()
        PaperExporter(db).exportDto(dto, "Selected", ExportFormat.JSON_INLINE, sink)

        val expected = StringBuilder()
        PaperJsonWriter.writePaperJson(expected, PaperStream.of(dto))
        assertEquals(expected.toString(), sink.toString("UTF-8"))

        val json = JSONObject(sink.toString("UTF-8"))
        assertFalse("per-paper JSON has no scheduling envelope", json.has("scheduling"))
    }

    private suspend fun selectionDto() = SelectionExport.paperDto(
        title = "Selected",
        questions = listOf("q1", "q2").map { repository.getQuestion(it)!! },
        categoryTitleById = mapOf("c1" to "First", "c2" to "Second"),
        passages = PaperExporter(db).passagesOfIds(emptyList())
    )

    private suspend fun dtoApkg(dto: com.mcqapp.data.io.PaperDto): ByteArray {
        val sink = ByteArrayOutputStream()
        PaperExporter(db).exportDto(dto, "Selected", ExportFormat.APKG, sink)
        return sink.toByteArray()
    }

    private suspend fun paperApkg(): ByteArray {
        val sink = ByteArrayOutputStream()
        PaperExporter(db).exportPaper("p1", ExportFormat.APKG, sink)
        return sink.toByteArray()
    }

    /** The `cards` rows of a package for cards that have actually been studied. */
    private fun reviewRows(apkg: ByteArray): List<String> {
        val collection = ZipInputStream(apkg.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "collection.anki2") return@use zip.readBytes()
            }
            error("collection.anki2 missing from package")
        }
        val file = File.createTempFile("apkg-schedule-test", ".anki2")
        file.writeBytes(collection)
        val collectionDb = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            val rows = mutableListOf<String>()
            collectionDb.rawQuery(
                "select type, queue, due, ivl, factor, reps, lapses from cards where type = 2 order by id",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    rows += "type=${c.getInt(0)} queue=${c.getInt(1)} due=${c.getInt(2)} " +
                        "ivl=${c.getInt(3)} factor=${c.getInt(4)} reps=${c.getInt(5)} lapses=${c.getInt(6)}"
                }
            }
            return rows
        } finally {
            collectionDb.close()
            file.delete()
        }
    }

    private suspend fun question(id: String, categoryId: String) = repository.saveQuestion(
        Question(
            id = id,
            categoryId = categoryId,
            text = "Q $id",
            options = listOf(QuestionOption("$id-a", "A"), QuestionOption("$id-b", "B")),
            correctOptionIds = setOf("$id-a")
        )
    )
}
