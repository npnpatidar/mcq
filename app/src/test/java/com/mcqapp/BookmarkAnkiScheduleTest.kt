package com.mcqapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.export.ExportFormat
import com.mcqapp.data.export.PaperExporter
import com.mcqapp.data.export.PaperJsonWriter
import com.mcqapp.data.export.PaperStream
import com.mcqapp.data.io.BookmarkExport
import com.mcqapp.data.io.Exporter
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.local.BookmarkEntity
import com.mcqapp.data.local.CardStateEntity
import com.mcqapp.data.repository.McqRepository
import com.mcqapp.domain.CardStateKind
import com.mcqapp.domain.DayBoundary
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
 * Follow-up to G06's DTO fix: the Bookmarks export was the remaining stream
 * path that rendered without a scheduling loader, so every studied bookmark
 * was written as a NEW_CARD while the same question exported from Library
 * carried its FSRS schedule. [PaperExporter.exportStream] now loads schedules
 * by default and both Bookmarks call sites pass the flag explicitly (pinned
 * by BookmarkExportSchedulingGuardTest). This test compares the two packages'
 * real `cards` rows per question; it fails on the old path (zero reviewed
 * rows against two).
 *
 * The JSON case pins the other half of the contract: the loader is consulted
 * by the Anki writer alone, so exporting a bookmark backup must not disturb a
 * single byte regardless of the flag.
 *
 * CI-only: opens a real SQLite database, which Robolectric cannot do on this
 * ARM64 host. It still has to compile here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BookmarkAnkiScheduleTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: McqRepository
    private var q1DueAt: Long = 0L
    private var q2DueAt: Long = 0L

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

        repository.ensurePaperAndCategory("p1", "Paper One", "c1", "First")
        question("q1", "c1")
        question("q2", "c1")
        // Bookmarked but never studied: Library's paper export has this extra
        // card, but it must never appear among the reviewed rows.
        question("q3", "c1")

        val now = System.currentTimeMillis()
        q1DueAt = now + 5 * 86_400_000L
        q2DueAt = now + 12 * 86_400_000L
        // Deliberately different stats: if both cards had the same numbers, a
        // swapped or positional mapping would pass this test.
        study("q1", ease = 2.6, intervalDays = 5, dueAt = q1DueAt, reps = 7, lapses = 1, now = now)
        study("q2", ease = 2.9, intervalDays = 12, dueAt = q2DueAt, reps = 3, lapses = 2, now = now)

        // Bookmarked newest-first; q3 is deliberately left unstudied.
        listOf("q1", "q2", "q3").forEachIndexed { index, id ->
            db.bookmarkDao().add(
                BookmarkEntity(questionId = id, createdAt = (index + 1).toLong())
            )
        }
    }

    @After
    fun tearDown() = runBlocking {
        repository.resetSchedulerConfig()
        db.close()
    }

    @Test
    fun bookmarkedStudiedQuestionsExportTheSameAnkiScheduleAsLibrary() = runBlocking {
        val stream = Exporter(db).bookmarkStream()!!
        val bookmarks = cardsOf(bookmarkApkg(stream), studiedOnly = true)
        val library = cardsOf(paperApkg(), studiedOnly = true)

        // The note's sort field is the question text; identifying rows by it
        // (rather than sorting the row strings) catches a swapped mapping.
        val byQuestion = { cards: CardsOf -> cards.rows.associateBy { it.key } }
        val fromBookmarks = byQuestion(bookmarks)
        val fromLibrary = byQuestion(library)

        assertEquals(
            "the two studied bookmarks keep their cards",
            setOf("Q q1", "Q q2"),
            fromBookmarks.keys
        )
        assertEquals(
            "Bookmarks' stream and Library's paper write the same schedule per question",
            fromLibrary.mapValues { it.value.schedule },
            fromBookmarks.mapValues { it.value.schedule }
        )
        assertEquals(
            "q1 carries its own FSRS stats, not a default",
            "type=2 queue=2 ivl=5 factor=2600 reps=7 lapses=1",
            fromBookmarks.getValue("Q q1").schedule
        )
        assertEquals(
            "q2 carries different FSRS stats, not q1's",
            "type=2 queue=2 ivl=12 factor=2900 reps=3 lapses=2",
            fromBookmarks.getValue("Q q2").schedule
        )
        assertTrue(
            "both rows are reviewed cards, not new ones: ${fromBookmarks.values.map { it.schedule }}",
            fromBookmarks.values.all { "type=2 queue=2" in it.schedule }
        )
        // Anki's `due` is a study-day count from the export's own collection
        // creation time. Compare it with that package's `crt`, not with the
        // other export's clock, so an export straddling 04:00 cannot flake.
        assertEquals(
            "q1's due day is anchored to the bookmark export's collection",
            expectedDueDays(bookmarks.crtSeconds, q1DueAt),
            fromBookmarks.getValue("Q q1").due
        )
        assertEquals(
            "q2's due day is anchored to the bookmark export's collection",
            expectedDueDays(bookmarks.crtSeconds, q2DueAt),
            fromBookmarks.getValue("Q q2").due
        )
        assertEquals(
            "Library agrees on q1's due day",
            expectedDueDays(library.crtSeconds, q1DueAt),
            fromLibrary.getValue("Q q1").due
        )
        assertEquals(
            "Library agrees on q2's due day",
            expectedDueDays(library.crtSeconds, q2DueAt),
            fromLibrary.getValue("Q q2").due
        )
    }

    @Test
    fun anExplicitSchedulingOptOutStillWritesNewCards() = runBlocking {
        // Schedules are on by default; an explicit false is the only way to
        // ask for a clean deck. Read every card, not just reviewed ones: a
        // learning card carrying real reps/factor, or an empty collection,
        // must fail this guard too.
        val stream = Exporter(db).bookmarkStream()!!
        val cards = cardsOf(
            bookmarkApkg(stream, includeScheduling = false), studiedOnly = false
        ).rows
        assertEquals("the opt-out export still writes all three cards", 3, cards.size)
        assertTrue(
            "every opt-out card is a NEW_CARD: ${cards.map { it.schedule }}",
            cards.all { it.schedule == "type=0 queue=0 ivl=0 factor=0 reps=0 lapses=0" }
        )
    }

    @Test
    fun bookmarkJsonExportStaysByteFaithfulWithSchedulingOptedIn() = runBlocking {
        // Opting into scheduling must not change a single byte of the JSON
        // backup: the loader is consulted by the Anki writer alone.
        val stream = Exporter(db).bookmarkStream()!!
        val sink = ByteArrayOutputStream()
        PaperExporter(db).exportStream(
            stream,
            BookmarkExport.PAPER_TITLE,
            ExportFormat.JSON_INLINE,
            sink,
            includeScheduling = true
        )

        val expected = StringBuilder()
        PaperJsonWriter.writePaperJson(expected, stream)
        assertEquals(expected.toString(), sink.toString("UTF-8"))

        val json = JSONObject(sink.toString("UTF-8"))
        assertFalse("per-bookmark JSON has no scheduling envelope", json.has("scheduling"))
    }

    private suspend fun study(
        id: String,
        ease: Double,
        intervalDays: Int,
        dueAt: Long,
        reps: Int,
        lapses: Int,
        now: Long
    ) = db.cardStateDao().upsert(
        CardStateEntity(
            paperId = "p1",
            questionId = id,
            ease = ease,
            intervalDays = intervalDays,
            dueAt = dueAt,
            reps = reps,
            lapses = lapses,
            leech = false,
            lastReviewedAt = now,
            contentHash = "hash-$id",
            difficulty = 5.0,
            stability = 9.0,
            cardState = CardStateKind.REVIEW
        )
    )

    private suspend fun bookmarkApkg(
        stream: PaperStream,
        includeScheduling: Boolean = true
    ): ByteArray {
        val sink = ByteArrayOutputStream()
        PaperExporter(db).exportStream(
            stream,
            BookmarkExport.PAPER_TITLE,
            ExportFormat.APKG,
            sink,
            includeScheduling = includeScheduling
        )
        return sink.toByteArray()
    }

    private suspend fun paperApkg(): ByteArray {
        val sink = ByteArrayOutputStream()
        PaperExporter(db).exportPaper("p1", ExportFormat.APKG, sink)
        return sink.toByteArray()
    }

    /** One exported card, keyed by its note's question text (`notes.sfld`). */
    private data class CardRow(
        val key: String,
        val type: Int,
        val queue: Int,
        val due: Int,
        val ivl: Int,
        val factor: Int,
        val reps: Int,
        val lapses: Int
    ) {
        /** The six schedule fields `due` is excluded: it comes from the export's own clock. */
        val schedule: String
            get() = "type=$type queue=$queue ivl=$ivl factor=$factor reps=$reps lapses=$lapses"
    }

    private data class CardsOf(val crtSeconds: Long, val rows: List<CardRow>)

    /** Every card row of a package, joined to its note so it can be keyed by question. */
    private fun cardsOf(apkg: ByteArray, studiedOnly: Boolean): CardsOf {
        val (collectionDb, file) = openCollection(apkg)
        try {
            val crtSeconds = collectionDb.rawQuery("select crt from col", null).use { c ->
                check(c.moveToFirst()) { "col.crt missing from package" }
                c.getLong(0)
            }
            val filter = if (studiedOnly) " where c.type = 2" else ""
            val rows = mutableListOf<CardRow>()
            collectionDb.rawQuery(
                "select n.sfld, c.type, c.queue, c.due, c.ivl, c.factor, c.reps, c.lapses " +
                    "from cards c join notes n on n.id = c.nid$filter order by n.sfld",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    rows += CardRow(
                        key = c.getString(0),
                        type = c.getInt(1),
                        queue = c.getInt(2),
                        due = c.getInt(3),
                        ivl = c.getInt(4),
                        factor = c.getInt(5),
                        reps = c.getInt(6),
                        lapses = c.getInt(7)
                    )
                }
            }
            return CardsOf(crtSeconds, rows)
        } finally {
            collectionDb.close()
            file.delete()
        }
    }

    private fun openCollection(
        bytes: ByteArray
    ): Pair<android.database.sqlite.SQLiteDatabase, File> {
        val collection = ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "collection.anki2") return@use zip.readBytes()
            }
            error("collection.anki2 missing from package")
        }
        val file = File.createTempFile("apkg-bookmark-schedule-test", ".anki2")
        file.writeBytes(collection)
        return android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null) to file
    }

    /** Mirrors `AnkiScheduling.toAnki`: study days from the export's own `crt`. */
    private fun expectedDueDays(crtSeconds: Long, dueAt: Long): Int =
        (
            DayBoundary.studyDayIndex(
                dueAt, DayBoundary.DEFAULT_DAY_START_HOUR, DayBoundary.defaultZone()
            ) - DayBoundary.studyDayIndex(
                crtSeconds * 1000L, DayBoundary.DEFAULT_DAY_START_HOUR, DayBoundary.defaultZone()
            )
            ).coerceAtLeast(0L).toInt()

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
