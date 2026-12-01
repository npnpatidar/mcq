package com.mcqapp

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mcqapp.data.io.Importer
import com.mcqapp.data.io.ImportOverrides
import com.mcqapp.data.io.LegacyParser
import com.mcqapp.data.io.McqFileDto
import com.mcqapp.data.io.StreamingImporter
import com.mcqapp.data.local.AppDatabase
import com.mcqapp.data.repository.SuspendStore
import com.mcqapp.domain.CardStateKind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream

/**
 * The streaming importer must leave the database in exactly the state the
 * whole-file importer would, otherwise the two paths disagree about what is a
 * duplicate, where a passage lives, or how questions are ordered. Each test
 * imports the same bytes through both and diffs the resulting tables row by
 * row, ignoring only the columns that legitimately vary between two runs
 * (creation timestamps and autoincrement ids).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StreamingImporterEquivalenceTest {

    private lateinit var wholeFileDb: AppDatabase
    private lateinit var streamingDb: AppDatabase

    @Before
    fun setup() {
        wholeFileDb = newDb()
        streamingDb = newDb()
    }

    @After
    fun teardown() {
        wholeFileDb.close()
        streamingDb.close()
    }

    private fun newDb(): AppDatabase {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    private suspend fun wholeFileImport(
        db: AppDatabase,
        json: String,
        updateAnswers: Boolean = false,
        times: Int = 1
    ) {
        val file: McqFileDto = LegacyParser.parse(ByteArrayInputStream(json.toByteArray()))
        repeat(times) { Importer(db, updateAnswersOnDuplicate = updateAnswers).import(file) }
    }

    private suspend fun streamingImport(
        db: AppDatabase,
        json: String,
        updateAnswers: Boolean = false,
        times: Int = 1,
        batchSize: Int = LegacyParser.IMPORT_BATCH_SIZE,
        captureSchedules: Boolean = false
    ) {
        val importer = StreamingImporter(
            db,
            updateAnswersOnDuplicate = updateAnswers,
            batchSize = batchSize,
            captureSchedules = captureSchedules
        )
        repeat(times) {
            importer.import(source = { ByteArrayInputStream(json.toByteArray()) })
        }
    }

    private suspend fun assertSameState() {
        assertEquals(dump(wholeFileDb), dump(streamingDb))
    }

    /** Every row of every import-relevant table, order-independent. */
    private fun dump(db: AppDatabase): List<String> {
        val sd = db.openHelper.writableDatabase
        // `question_tags` is here on purpose: a refresh path that rewrites the
        // CSV pair and forgets the index would otherwise diverge in a table
        // nobody diffs, and the two importers would stay "equivalent" with
        // one of them leaving a dead tag row behind.
        val tables = listOf(
            "papers", "categories", "questions", "options", "correct_answers",
            "passages", "bookmarks", "attempts", "question_results", "question_stats",
            "card_state", "question_tags"
        )
        val out = mutableListOf<String>()
        for (table in tables) {
            sd.query("SELECT * FROM $table").use { cursor ->
                val columns = cursor.columnNames
                while (cursor.moveToNext()) {
                    val cells = columns.indices.mapNotNull { i ->
                        val name = columns[i]
                        val volatile = name == "createdAt" ||
                            (table == "attempts" && name == "id") ||
                            (table == "question_results" && name == "id")
                        if (volatile) null else "$name=${cursor.getString(i)}"
                    }
                    out += "$table: " + cells.joinToString(",")
                }
            }
        }
        return out.sorted()
    }

    private val richBank = """
    {
      "version": 2,
      "papers": [
        {
          "id": "p1",
          "title": "Paper",
          "description": "d",
          "duration": 45,
          "negative": 0.25,
          "categories": [
            {"id": "a", "title": "A", "questions": [
              {"id": "q1", "text": "One", "options": ["x", "y"], "correctOptionIds": ["x"], "passageId": "ps1"},
              {"id": "q2", "text": "Two", "options": ["x", "y"], "correctOptionIds": ["y"], "difficulty": "hard", "marks": 3, "tags": ["t1", "t2"]}
            ]},
            {"id": "b", "title": "B", "questions": [
              {"id": "q3", "text": "Three", "options": ["x", "y"], "correctOptionIds": ["x"], "passageId": "ps1"}
            ]},
            {"id": "c", "title": "C"}
          ],
          "questions": [
            {"id": "root1", "text": "Root", "options": ["x", "y"], "correctOptionIds": ["x"]}
          ]
        }
      ],
      "passages": [
        {"id": "ps1", "title": "Passage", "text": "Body"}
      ],
      "bookmarks": ["q1", "q2"],
      "attempts": [
        {"paperId": "p1", "title": "Attempt", "totalQuestions": 1, "correctCount": 1,
         "results": [{"questionId": "q1", "text": "One", "optionsJson": "[]",
                      "correctOptionIds": "x", "selectedOptionIds": "x", "isCorrect": true}]}
      ]
    }
    """.trimIndent()

    @Test
    fun aFreshRichImportMatches() = runBlocking {
        wholeFileImport(wholeFileDb, richBank)
        streamingImport(streamingDb, richBank)
        assertSameState()
    }

    @Test
    fun splitAcrossManyBatchesMatches() = runBlocking {
        val n = 11
        val questions = (1..n).joinToString(",") {
            """{"id":"q$it","text":"Q$it","options":["a","b"],"correctOptionIds":["a"]}"""
        }
        val json = """{"papers":[{"id":"p","title":"P","categories":[{"id":"c","title":"C","questions":[$questions]}]}]}"""
        wholeFileImport(wholeFileDb, json)
        streamingImport(streamingDb, json, batchSize = 1)
        assertSameState()
    }

    @Test
    fun changedPassageReimportKeepsFlagsInBothImporters() = runBlocking {
        // Both importers reset a changed passage's member schedules. The
        // learner's suspend/bury decisions must outlive that reset (G07), and
        // the two paths must still agree row for row afterwards.
        fun bank(body: String, withSchedules: Boolean): String {
            val schedules = listOf("q1", "q2", "q3").joinToString(",") { id ->
                "\"$id\": {\"ease\":2.6,\"intervalDays\":5,\"dueAt\":123,\"reps\":7," +
                    "\"lastReviewedAt\":1000,\"difficulty\":4.2,\"stability\":5.0," +
                    "\"cardState\":\"REVIEW\",\"reviewCount\":7}"
            }
            return """
            {
              "version": 2,
              "papers": [
                {"id":"p1","title":"P","categories":[
                  {"id":"c1","title":"C","questions":[
                    {"id":"q1","text":"One","options":["a","b"],"correctOptionIds":["a"],"passageId":"ps1"},
                    {"id":"q2","text":"Two","options":["a","b"],"correctOptionIds":["a"],"passageId":"ps1"},
                    {"id":"q3","text":"Three","options":["a","b"],"correctOptionIds":["a"],"passageId":"ps1"}
                  ]}
                ]}
              ],
              "passages": [{"id":"ps1","title":"Passage","text":"$body"}]
              ${if (withSchedules) ",\"scheduling\": {$schedules}" else ""}
            }
            """.trimIndent()
        }

        val first = bank("Old body", withSchedules = true)
        wholeFileImport(wholeFileDb, first)
        streamingImport(streamingDb, first, captureSchedules = true)
        listOf(wholeFileDb, streamingDb).forEach { db ->
            assertEquals(CardStateKind.REVIEW, db.cardStateDao().get("p1", "q1")!!.cardState)
            assertTrue(db.cardStateDao().get("p1", "q1")!!.reps > 0)
        }
        listOf(wholeFileDb, streamingDb).forEach { db ->
            val hidden = SuspendStore(db)
            hidden.suspend("p1", "q1")
            hidden.bury("p1", "q2", 9_999L)
        }

        val changed = bank("New body", withSchedules = false)
        wholeFileImport(wholeFileDb, changed)
        streamingImport(streamingDb, changed)
        assertSameState()
        listOf(wholeFileDb, streamingDb).forEach { db ->
            val q1 = db.cardStateDao().get("p1", "q1")
            val q2 = db.cardStateDao().get("p1", "q2")
            assertNotNull("suspend survives a passage re-import", q1)
            assertNotNull("bury survives a passage re-import", q2)
            assertTrue(q1!!.suspended)
            assertEquals(9_999L, q2!!.buriedUntil)
            for (state in listOf(q1, q2)) {
                assertEquals(CardStateKind.NEW, state.cardState)
                assertEquals(0, state.reps)
                assertEquals(0L, state.dueAt)
            }
            // The normal member's whole row is still dropped.
            assertEquals(null, db.cardStateDao().get("p1", "q3"))
        }
    }

    @Test
    fun reimportingAnIdenticalBankMatches() = runBlocking {
        wholeFileImport(wholeFileDb, richBank, times = 2)
        streamingImport(streamingDb, richBank, times = 2)
        assertSameState()
        // Reports are data classes; the second pass is the interesting one.
        val wholeReport = Importer(wholeFileDb).import(
            LegacyParser.parse(ByteArrayInputStream(richBank.toByteArray()))
        )
        val streamReport = StreamingImporter(streamingDb)
            .import(source = { ByteArrayInputStream(richBank.toByteArray()) })
        assertEquals(wholeReport, streamReport)
        assertSameState()
    }

    @Test
    fun aSecondImportOnTheSameInstanceStillParses() = runBlocking {
        wholeFileImport(wholeFileDb, richBank, times = 2)
        // One instance, two runs: the importer's own source doc on [import]
        // promises a retry may open the same bytes again on the same object,
        // so the second run must parse again too. Everything already exists,
        // so the second report is the all-duplicates one — and it must not
        // be the all-zeros report of a parse whose every offer was already
        // cancelled by a run-scoped flag that outlived its run.
        val importer = StreamingImporter(streamingDb)
        val first = importer.import(source = { ByteArrayInputStream(richBank.toByteArray()) })
        // Four questions: the bank's three categorized ones and the
        // paper-level one, which the importer folds into the paper's
        // Uncategorized category.
        assertEquals(4, first.newQuestions)
        val second = importer.import(source = { ByteArrayInputStream(richBank.toByteArray()) })
        assertEquals(
            "the second run must parse again: $second",
            first.newQuestions,
            second.duplicateQuestions
        )
        assertEquals(0, second.newQuestions)
        assertSameState()
    }

    /**
     * A re-import that changes ONLY a tag takes the duplicate-refresh path in
     * both importers, and that path used to rewrite the CSV pair and return —
     * leaving the old `question_tags` row behind in the streaming importer.
     * `question_tags` is in the dump now, so a one-sided reintroduction of
     * that divergence shows up here instead of passing silently.
     */
    @Test
    fun aChangedTagRefreshesTheIndexIdentically() = runBlocking {
        // q2 is the bank's tagged question; the content hash ignores tags, so
        // this file is a duplicate whose non-hashed fields differ.
        val retagged = richBank.replace(
            """"tags": ["t1", "t2"]""",
            """"tags": ["t2", "t3"]"""
        )
        wholeFileImport(wholeFileDb, richBank)
        wholeFileImport(wholeFileDb, retagged, updateAnswers = true)
        streamingImport(streamingDb, richBank)
        streamingImport(streamingDb, retagged, updateAnswers = true)
        assertSameState()
        // The refreshed row really carries the new list, so an index that
        // matched only because both sides were stale would fail here.
        listOf(wholeFileDb, streamingDb).forEach { db ->
            assertEquals("t2,t3", db.questionDao().getById("q2")!!.tags)
            assertEquals(
                "the index must name exactly the refreshed tags",
                listOf("t2", "t3"),
                db.questionTagDao().tagsForQuestions(listOf("q2")).map { it.tag }.sorted()
            )
        }
    }

    @Test
    fun aChangedAnswerKeyRefreshesIdentically() = runBlocking {
        val corrected = richBank.replace(
            """{"id": "q1", "text": "One", "options": ["x", "y"], "correctOptionIds": ["x"], "passageId": "ps1"}""",
            """{"id": "q1", "text": "One", "options": ["x", "y"], "correctOptionIds": ["y"], "passageId": "ps1"}"""
        )
        wholeFileImport(wholeFileDb, richBank)
        wholeFileImport(wholeFileDb, corrected, updateAnswers = true)
        streamingImport(streamingDb, richBank)
        streamingImport(streamingDb, corrected, updateAnswers = true)
        assertSameState()
    }

    @Test
    fun aChangedQuestionBodyUpdatesIdentically() = runBlocking {
        val changed = richBank.replace("\"text\": \"Three\"", "\"text\": \"Three (edited)\"")
        wholeFileImport(wholeFileDb, richBank)
        wholeFileImport(wholeFileDb, changed)
        streamingImport(streamingDb, richBank)
        streamingImport(streamingDb, changed)
        assertSameState()
    }

    @Test
    fun aSecondPaperToTheSameLibraryMatches() = runBlocking {
        val second = """{"papers":[{"id":"p2","title":"Second","categories":[{"id":"z","title":"Z","questions":[{"id":"z1","text":"Zed","options":["a","b"],"correctOptionIds":["a"]}]}]}]}"""
        wholeFileImport(wholeFileDb, richBank)
        wholeFileImport(wholeFileDb, second)
        streamingImport(streamingDb, richBank)
        streamingImport(streamingDb, second)
        assertSameState()
    }

    /** A brand-new paper with a category that names no questions at all. */
    private val emptyCategoryBank = """
    {
      "papers": [
        {
          "id": "p-empty",
          "title": "Empty Section Paper",
          "categories": [
            {"id": "ec", "title": "Empty Cat"}
          ]
        }
      ]
    }
    """.trimIndent()

    /**
     * A new paper with ZERO questions is not the whole-file importer's
     * "all questions already exist" case — its `incomingHashes` is empty, so
     * the skip does not fire and even an empty category is created. The
     * streaming skip dropped it, because "nothing needed writing" was read as
     * "everything was a duplicate".
     */
    @Test
    fun aNewPaperWithAnEmptyCategoryMatches() = runBlocking {
        wholeFileImport(wholeFileDb, emptyCategoryBank)
        streamingImport(streamingDb, emptyCategoryBank)
        assertSameState()
        // Both wrote the row for real, rather than both writing nothing.
        assertEquals("Empty Cat", wholeFileDb.categoryDao().getById("ec")!!.title)
        assertEquals("Empty Cat", streamingDb.categoryDao().getById("ec")!!.title)
    }

    /**
     * The skip that the zero-question case must not join: a brand-new paper
     * whose questions all already exist adds nothing, categories included.
     * Seeded first under another paper so the hashes are already in the
     * library when the copy arrives.
     */
    @Test
    fun aNewPaperOfAllDuplicatesIsStillSkipped() = runBlocking {
        val questions = """[
            {"id":"d1","text":"Dup One","options":["a","b"],"correctOptionIds":["a"]},
            {"id":"d2","text":"Dup Two","options":["a","b"],"correctOptionIds":["b"]}
        ]"""
        val seed = """{"papers":[{"id":"p-seed","title":"Seed","categories":[{"id":"sc","title":"Seed Cat","questions":$questions}]}]}"""
        val copy = """{"papers":[{"id":"p-copy","title":"Copy","categories":[{"id":"cc","title":"Copy Cat","questions":$questions}]}]}"""

        wholeFileImport(wholeFileDb, seed)
        streamingImport(streamingDb, seed)
        wholeFileImport(wholeFileDb, copy)
        // Keep the copy's report: an all-duplicate paper is not counted as new.
        val copyReport = StreamingImporter(streamingDb)
            .import(source = { ByteArrayInputStream(copy.toByteArray()) })
        assertSameState()
        // The skipped paper leaves no shell and no categories.
        assertNull(streamingDb.paperDao().getById("p-copy"))
        assertNull(streamingDb.categoryDao().getById("cc"))
        assertEquals(0, copyReport.newPapers)
    }

    private val singleCategoryBank = """
    {
      "papers": [
        {
          "id": "p1",
          "title": "Original",
          "description": "orig",
          "duration": 10,
          "negative": 0.0,
          "categories": [
            {"id": "c", "title": "Original Cat", "questions": [
              {"id": "q1", "text": "One", "options": ["a", "b"], "correctOptionIds": ["a"]},
              {"id": "q2", "text": "Two", "options": ["a", "b"], "correctOptionIds": ["b"]},
              {"id": "q3", "text": "Three", "options": ["a", "b"], "correctOptionIds": ["a"]}
            ]}
          ]
        }
      ]
    }
    """.trimIndent()

    /**
     * The preview overrides are the streaming twin of assembling an edited
     * copy: meta, category rename and a deleted question. Importing the
     * assembled DTO through the whole-file importer must land the same rows.
     */
    @Test
    fun previewMetaDeleteAndRenameMatchTheAssembledFile() = runBlocking {
        val original = LegacyParser.parse(ByteArrayInputStream(singleCategoryBank.toByteArray()))
        val paper = original.papers.first()
        val assembled = original.copy(
            papers = listOf(
                paper.copy(
                    title = "New Title",
                    description = "New Desc",
                    durationMinutes = 30,
                    negativeMarking = 0.5,
                    categories = listOf(
                        paper.categories.first().copy(
                            title = "Renamed",
                            questions = paper.categories.first().questions.filter { it.id != "q2" }
                        )
                    )
                )
            )
        )
        Importer(wholeFileDb).import(assembled)

        StreamingImporter(
            streamingDb,
            overrides = ImportOverrides(
                paperTitle = "New Title",
                paperDescription = "New Desc",
                durationMinutes = 30,
                negativeMarking = 0.5,
                categoryTitle = "Renamed",
                deletedIds = setOf("q2")
            )
        ).import(source = { ByteArrayInputStream(singleCategoryBank.toByteArray()) })
        assertSameState()
    }

    /**
     * The library's "Export all" shape: more than one paper, and review
     * progress in the tail. The whole-file importer applies `scheduling` to the
     * questions it accepts; a streamed import that did not would silently drop
     * every schedule the export carried.
     */
    private val scheduledTwoPaperBank = """
    {
      "version": 2,
      "papers": [
        {
          "id": "p1",
          "title": "First",
          "categories": [
            {"id": "c1", "title": "C1", "questions": [
              {"id": "q1", "text": "One", "options": ["a","b"], "correctOptionIds": ["a"]},
              {"id": "q2", "text": "Two", "options": ["a","b"], "correctOptionIds": ["b"]}
            ]}
          ]
        },
        {
          "id": "p2",
          "title": "Second",
          "categories": [
            {"id": "c2", "title": "C2", "questions": [
              {"id": "q3", "text": "Three", "options": ["a","b"], "correctOptionIds": ["a"]}
            ]}
          ]
        }
      ],
      "scheduling": {
        "q1": {"ease": 2.6, "intervalDays": 5, "dueAt": 1000, "reps": 3, "lapses": 1,
               "cardState": "REVIEW", "lastReviewedAt": 900, "difficulty": 4.5,
               "stability": 12.5, "reviewCount": 4},
        "q3": {"ease": 2.4, "intervalDays": 2, "dueAt": 2000, "reps": 1, "lapses": 0,
               "cardState": "LEARNING", "lastReviewedAt": 1900, "difficulty": 6.0,
               "stability": 3.25, "reviewCount": 1}
      }
    }
    """.trimIndent()

    @Test
    fun aMultiPaperBankWithReviewProgressMatches() = runBlocking {
        wholeFileImport(wholeFileDb, scheduledTwoPaperBank)
        streamingImport(streamingDb, scheduledTwoPaperBank, captureSchedules = true)
        assertSameState()
        // The schedule landed on the question of the second paper too, not just
        // the previewed first one.
        assertEquals(2000L, streamingDb.cardStateDao().get("p2", "q3")!!.dueAt)
    }

    /**
     * A re-import skips the duplicate, so the file's stale schedule must not
     * roll back a card the user has since moved on with — the same rule the
     * whole-file importer follows.
     */
    @Test
    fun aReimportDoesNotRollBackAMovedOnCard() = runBlocking {
        wholeFileImport(wholeFileDb, scheduledTwoPaperBank)
        streamingImport(streamingDb, scheduledTwoPaperBank, captureSchedules = true)
        for (db in listOf(wholeFileDb, streamingDb)) {
            val moved = db.cardStateDao().get("p1", "q1")!!.copy(reps = 9, dueAt = 99999)
            db.cardStateDao().upsert(moved)
        }
        wholeFileImport(wholeFileDb, scheduledTwoPaperBank)
        streamingImport(streamingDb, scheduledTwoPaperBank, captureSchedules = true)
        assertSameState()
        assertEquals(99999L, wholeFileDb.cardStateDao().get("p1", "q1")!!.dueAt)
        assertEquals(99999L, streamingDb.cardStateDao().get("p1", "q1")!!.dueAt)
    }

    /**
     * The import tail folds a passage's strays — members the file scattered
     * across other categories — into the passage's own category, beside the
     * group in member order. The fold only reads each member's id and
     * category, so it went over to an (id, categoryId) projection instead of
     * materialising every member's full row; this pins the fold's whole
     * observable outcome — which strays folded, in what order, with what
     * sortOrder — identically through both importers. What the projection
     * saves (the heap of the full rows) is not observable in a unit test;
     * the memory argument is structural, and the audit mutant is the
     * projection's absence, under which this suite stays green.
     */
    @Test
    fun passageStraysFoldInTheSameOrderThroughBothImporters() = runBlocking {
        // The categories are in the file in an order their ids do not sort
        // by (c, b, a), so the fold's own order — the members grouped by
        // their category, then by their sortOrder — differs from the order
        // the file's questions were written in (qc, qb2, qb1, qa). A fold
        // that followed the write order would put qb2 first; the query's
        // grouping puts qa first, and B's two keep their stored order
        // (qb2 was written before qb1, so it is qb2's turn first).
        val bank = """
            {
              "papers": [
                {
                  "id": "p1", "title": "Paper", "categories": [
                    {"id": "c", "title": "C", "questions": [
                      {"id": "qc", "text": "Member in the passage category",
                       "options": ["x", "y"], "correctOptionIds": ["x"],
                       "passageId": "ps"}
                    ]},
                    {"id": "b", "title": "B", "questions": [
                      {"id": "qb2", "text": "Stray two",
                       "options": ["x", "y"], "correctOptionIds": ["y"],
                       "passageId": "ps"},
                      {"id": "qb1", "text": "Stray one",
                       "options": ["x", "y"], "correctOptionIds": ["x"],
                       "passageId": "ps"}
                    ]},
                    {"id": "a", "title": "A", "questions": [
                      {"id": "qa", "text": "Stray from another category",
                       "options": ["x", "y"], "correctOptionIds": ["y"],
                       "passageId": "ps"}
                    ]}
                  ]
                }
              ],
              "passages": [
                {"id": "ps", "title": "Passage", "text": "Shared context."}
              ]
            }
        """.trimIndent()
        wholeFileImport(wholeFileDb, bank)
        streamingImport(streamingDb, bank)
        assertSameState()
        for (db in listOf(wholeFileDb, streamingDb)) {
            val byId = db.query(
                "SELECT id, sortOrder, categoryId FROM questions WHERE passageId = 'ps'",
                null
            ).use { c ->
                buildMap {
                    while (c.moveToNext()) put(c.getString(0), c.getInt(1) to c.getString(2))
                }
            }
            assertEquals(
                "every member folds into the passage category, beside the group " +
                    "in member order",
                mapOf(
                    "qc" to (0 to "c"),
                    "qa" to (1 to "c"),
                    "qb2" to (2 to "c"),
                    "qb1" to (3 to "c")
                ),
                byId
            )
        }
    }

    @Test
    fun progressIsMonotonicAndEndsAtTheTotal() = runBlocking {
        val n = 7
        val questions = (1..n).joinToString(",") {
            """{"id":"q$it","text":"Q$it","options":["a","b"],"correctOptionIds":["a"]}"""
        }
        val json = """{"papers":[{"id":"p","title":"P","categories":[{"id":"c","title":"C","questions":[$questions]}]}]}"""
        val seen = mutableListOf<Int>()
        StreamingImporter(streamingDb, batchSize = 2)
            .import({ ByteArrayInputStream(json.toByteArray()) }) { seen += it }
        assertEquals(listOf(2, 4, 6, 7), seen)
    }

    /**
     * The bookmark tail is paged, and each page is now restored with one
     * chunked read plus one bulk insert instead of a query/statement per id.
     * A page of 600 crosses the 500-bind chunk boundary, and 1,200 ids cross
     * several parser pages, so this pins both the rows and the report count.
     */
    @Test
    fun aBackupWithManyBookmarksRestoresTheSameRowsAndCount() = runBlocking {
        val n = 1_200
        val questions = (1..n).joinToString(",") {
            """{"id":"q$it","text":"Q$it","options":["a","b"],"correctOptionIds":["a"]}"""
        }
        val bookmarks = (1..n).map { "\"q$it\"" }.joinToString(",")
        val json = """{"version":2,"papers":[{"id":"p","title":"P","categories":[{"id":"c","title":"C","questions":[$questions]}]}],"bookmarks":[$bookmarks]}"""

        val wholeReport = Importer(wholeFileDb).import(
            LegacyParser.parse(ByteArrayInputStream(json.toByteArray()))
        )
        val streamReport = StreamingImporter(streamingDb, batchSize = 600)
            .import(source = { ByteArrayInputStream(json.toByteArray()) })

        assertSameState()
        assertEquals(n, wholeReport.restoredBookmarks)
        assertEquals("the bulk path reports the same count", wholeReport.restoredBookmarks,
            streamReport.restoredBookmarks)
        assertEquals(n, wholeFileDb.bookmarkDao().countAll())
        assertEquals(n, streamingDb.bookmarkDao().countAll())
    }

    /**
     * Two file categories with the same title collapse onto one stored row in
     * this paper. The whole-file importer used to ask the database for the max
     * before every insert; it now caches that max per category. The cache must
     * still count on from the row's current max when the second category is
     * written, exactly as the streaming twin's re-read does.
     */
    @Test
    fun sortOrdersMatchWhenTwoCategoriesResolveToOneRow() = runBlocking {
        val questionsA = (1..3).joinToString(",") {
            """{"id":"qa$it","text":"QA$it","options":["a","b"],"correctOptionIds":["a"]}"""
        }
        val questionsB = (4..6).joinToString(",") {
            """{"id":"qb$it","text":"QB$it","options":["a","b"],"correctOptionIds":["a"]}"""
        }
        val json = """
            {"papers":[{"id":"p","title":"P","categories":[
              {"id":"ca","title":"Same","questions":[$questionsA]},
              {"id":"cb","title":"Same","questions":[$questionsB]}
            ]}]}
        """.trimIndent()

        wholeFileImport(wholeFileDb, json)
        streamingImport(streamingDb, json)
        assertSameState()
        val ids = (1..6).map { "q${if (it <= 3) "a$it" else "b$it"}" }
        for (db in listOf(wholeFileDb, streamingDb)) {
            assertEquals(
                ids.mapIndexed { index, id -> id to index }.toMap(),
                db.questionDao().getByIds(ids).associate { it.id to it.sortOrder }
            )
        }
    }

    /**
     * An update whose id already exists in another category MOVES the row: it
     * keeps its stored sortOrder but changes the real max of both categories.
     * The pre-cache importer asked the database before every insert, so a
     * cached max that ignores the move gives the wrong order to the next new
     * question in either category.
     *
     * Seed A with eleven questions (qa11 at 10). Re-import a file whose B runs
     * `b1, qa11 (edited), b2`, then whose A adds `aNew`. Expected orders come
     * from the database max at each insert:
     *   b1 = 0 (empty B), qa11 = 10 (moved at its stored order),
     *   b2 = 11 (B's max is now 10), aNew = 10 (A's max fell to 9 when qa11 left).
     */
    @Test
    fun movingAHighSortQuestionBetweenCategoriesRefreshesBothMaxes() = runBlocking {
        val seedQuestions = (1..11).joinToString(",") { i ->
            """{"id":"qa$i","text":"A$i","options":["a","b"],"correctOptionIds":["a"]}"""
        }
        val seed = """
            {"papers":[{"id":"p","title":"P","categories":[
              {"id":"ca","title":"A","questions":[$seedQuestions]}
            ]}]}
        """.trimIndent()
        val move = """
            {"papers":[{"id":"p","title":"P","categories":[
              {"id":"cb","title":"B","questions":[
                {"id":"b1","text":"B1","options":["a","b"],"correctOptionIds":["a"]},
                {"id":"qa11","text":"A11 edited","options":["a","b"],"correctOptionIds":["a"]},
                {"id":"b2","text":"B2","options":["a","b"],"correctOptionIds":["a"]}
              ]},
              {"id":"ca","title":"A","questions":[
                {"id":"aNew","text":"New in A","options":["a","b"],"correctOptionIds":["a"]}
              ]}
            ]}]}
        """.trimIndent()

        wholeFileImport(wholeFileDb, seed)
        streamingImport(streamingDb, seed)
        wholeFileImport(wholeFileDb, move)
        streamingImport(streamingDb, move)

        assertSameState()
        for (db in listOf(wholeFileDb, streamingDb)) {
            assertEquals(
                mapOf("b1" to 0, "qa11" to 10, "b2" to 11, "aNew" to 10),
                db.questionDao().getByIds(listOf("b1", "qa11", "b2", "aNew"))
                    .associate { it.id to it.sortOrder }
            )
            assertEquals("qa11 really moved into B", "cb", db.questionDao().getById("qa11")!!.categoryId)
        }
    }
}
