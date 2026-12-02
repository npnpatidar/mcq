package com.mcqapp

import com.mcqapp.data.anki.AnkiPackageReader
import com.mcqapp.data.anki.AnkiPackageWriter
import com.mcqapp.data.io.CategoryDto
import com.mcqapp.data.io.OptionDto
import com.mcqapp.data.io.PaperDto
import com.mcqapp.data.io.QuestionDto
import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.Passage
import com.mcqapp.util.chemCellHtml
import android.database.sqlite.SQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipInputStream

/**
 * The app's own export must be readable by its own import, which is the whole
 * point of the schema-11 choice: Anki upgrades a legacy package on import, and
 * we read back both what we wrote and what Anki left after that upgrade.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnkiRoundTripTest {

    @Test
    fun exportedDeckReadsBackAsTheSameQuestion() {
        val paper = PaperDto(
            id = "p1",
            title = "Biology",
            categories = listOf(
                CategoryDto(
                    id = "c1",
                    title = "Cells",
                    questions = listOf(
                        QuestionDto(
                            id = "q1",
                            text = "Which organelle makes ATP?",
                            image = "data:image/png;base64,iVBORw0KGgo=",
                            options = listOf(
                                OptionDto("a", "Mitochondrion"),
                                OptionDto("b", "Ribosome"),
                                OptionDto("c", "Nucleus")
                            ),
                            correctOptionIds = listOf("a"),
                            explanation = "ATP synthase sits on the inner membrane.",
                            difficulty = "medium",
                            marks = 2.0,
                            tags = listOf("biology")
                        )
                    )
                )
            )
        )

        val apkg = apkgOf(paper)
        val read = AnkiPackageReader.read(apkg)

        assertEquals(0, read.recallCount)
        assertEquals(1, read.file.papers.size)
        val readPaper = read.file.papers.single()
        assertEquals("Biology", readPaper.title)
        val category = readPaper.categories.single()
        assertEquals("Cells", category.title)
        val q = category.questions.single()
        assertEquals(paper.categories.single().questions.single().text, q.text)
        assertEquals(listOf("Mitochondrion", "Ribosome", "Nucleus"), q.options.map { it.text })
        assertEquals(1, q.correctOptionIds.size)
        assertEquals("Mitochondrion", q.options.single { it.id == q.correctOptionIds.single() }.text)
        assertEquals("ATP synthase sits on the inner membrane.", q.explanation)
        assertEquals("data:image/png;base64,iVBORw0KGgo=", q.image)
    }

    @Test
    fun passageMembersRoundTripWithTheirSharedContext() {
        val paper = PaperDto(
            id = "p1",
            title = "Reading",
            categories = listOf(
                CategoryDto(
                    id = "c1",
                    title = "Cells",
                    questions = listOf(
                        QuestionDto(
                            id = "q1",
                            text = "Which organelle makes ATP?",
                            options = listOf(OptionDto("a", "Mitochondrion"), OptionDto("b", "Ribosome")),
                            correctOptionIds = listOf("a"),
                            explanation = "ATP synthase.",
                            passageId = "passage-1"
                        ),
                        QuestionDto(
                            id = "q2",
                            text = "Where does glycolysis happen?",
                            options = listOf(OptionDto("a", "Cytosol"), OptionDto("b", "Nucleus")),
                            correctOptionIds = listOf("a"),
                            explanation = "Cytoplasm.",
                            passageId = "passage-1"
                        )
                    )
                )
            )
        )
        val passages = mapOf(
            "passage-1" to Passage(
                id = "passage-1",
                categoryId = "c1",
                title = "Energy",
                elements = listOf(com.mcqapp.domain.ContentElement.TextElement("Cells make ATP."))
            )
        )

        val apkg = apkgOf(paper, passages = passages)
        val read = AnkiPackageReader.read(apkg)

        // The reader rebuilds the passage block from the payload blob, so the
        // round trip restores the grouping without a database lookup.
        val passage = read.file.passages.single()
        assertEquals("passage-1", passage.id)
        assertEquals("Energy", passage.title)
        assertEquals("Cells make ATP.", passage.elements
            .filterIsInstance<com.mcqapp.domain.ContentElement.TextElement>()
            .joinToString("") { it.text })
        val questions = read.file.papers.single().categories.single().questions
        assertEquals(listOf("passage-1", "passage-1"), questions.map { it.passageId })
        // The passage sits on the front of every member's card, above the stem.
        val fronts = collectionFields(apkg).map { it.substringBefore("\u001f") }
        assertEquals(2, fronts.size)
        assertTrue(fronts.all { it.contains("Energy") && it.contains("Cells make ATP.") })
    }

    /**
     * A picture inside a table that belongs to a passage follows the same
     * media path: one spooled file referenced by filename, no data URI in the
     * readable field, and the payload returns the table cell unchanged.
     */
    @Test
    fun aPassageTablePictureRoundTripsAndStaysOutOfTheField() {
        val png =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val cell = "See <img src=\"$png\">"
        val passage = Passage(
            id = "passage-1",
            categoryId = "c1",
            title = "Data",
            elements = listOf(ContentElement.TableElement(listOf(listOf(cell))))
        )
        val paper = PaperDto(
            id = "p1",
            title = "Reading",
            categories = listOf(
                CategoryDto(
                    id = "c1",
                    title = "Cells",
                    questions = listOf(
                        QuestionDto(
                            id = "q1",
                            text = "Which cell?",
                            passageId = "passage-1",
                            options = listOf(OptionDto("a", "Rod")),
                            correctOptionIds = listOf("a")
                        )
                    )
                )
            )
        )

        val apkg = apkgOf(paper, passages = mapOf("passage-1" to passage))
        val read = AnkiPackageReader.read(apkg)

        assertEquals(0, read.missingMedia)
        val restored = read.file.passages.single()
        assertEquals(
            listOf(listOf(cell)),
            restored.elements.filterIsInstance<ContentElement.TableElement>().single().rows
        )
        val front = collectionFields(apkg).single().substringBefore("\u001f")
        assertTrue(front, front.contains("mcqapp-0.png"))
        assertFalse("no data URI may be written as text", front.contains("data:"))
        assertFalse(front.contains("base64"))
    }

    private fun collectionFields(apkg: ByteArray): List<String> {
        val collection = ZipInputStream(apkg.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && entry.name != "collection.anki2") entry = zip.nextEntry
            entry?.let { zip.readBytes() } ?: throw AssertionError("no collection.anki2")
        }
        val file = File.createTempFile("apkg-roundtrip", ".anki2")
        file.writeBytes(collection)
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            val fields = mutableListOf<String>()
            db.rawQuery("select flds from notes order by id", null).use { c ->
                while (c.moveToNext()) fields += c.getString(0)
            }
            return fields
        } finally {
            db.close()
            file.delete()
        }
    }

    /**
     * A stem that is only a picture exists fine in Anki (field-0 is nothing
     * but the `<img>`); the reader used to blank-strip it to "" and return
     * null, so the note VANISHED from the deck with no counter and no warning,
     * and the writer's sfld/csum disagreed with the front it indexed. The
     * reader keeps the note — the image travels as `question.image` — and the
     * writer's sfld carries the stem's img form. The completely-empty stem
     * (neither text nor image) is still dropped, now counted and warned.
     */
    @Test
    fun anImageOnlyStemIsNotVanishedOnRoundTrip() {
        val imgSrc = "data:image/png;base64,iVBORw0KGgo="
        val paper = PaperDto(
            id = "p1",
            title = "Diagrams",
            categories = listOf(
                CategoryDto(
                    id = "c1",
                    title = "Figures",
                    questions = listOf(
                        QuestionDto(
                            id = "q1",
                            text = "",
                            image = imgSrc,
                            options = listOf(OptionDto("a", "Yes"), OptionDto("b", "No")),
                            correctOptionIds = listOf("a"),
                            explanation = "The diagram shows it."
                        )
                    )
                )
            )
        )
        val apkg = apkgOf(paper)
        val read = AnkiPackageReader.read(apkg)
        val q = read.file.papers.single().categories.single().questions.single()
        assertEquals("", q.text)
        assertEquals(imgSrc, q.image)
        // The card front keeps the picture for Anki's own display/template.
        val front = collectionFields(apkg).single().substringBefore("\u001f")
        assertTrue("front must carry the <img>", front.contains("<img"))

        // The sort field is the stem's img-included form, not "" (whose blank
        // csum disagreed with the front it indexed for the same shape).
        val sfld = collectionSortFields(apkg).single()
        assertTrue("sfld must name the image, got \"$sfld\"", sfld.contains("<img"))
    }

    /**
     * A payload that omits the `image` key (older or hand-edited one) used to
     * fall back to the first `<img>` on the question half of the front — and
     * splitFront's "question half" keeps the passage block, whose picture was
     * embedded above the stem. The passage was then also restored separately
     * with its own picture: duplicated under questions.image, the stem showed
     * it twice, and any branching on question.image != null misdirected.
     */
    @Test
    fun aPassagePictureIsNotAttributedToItsMemberQuestion() {
        val pngSrc =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val paper = PaperDto(
            id = "p1",
            title = "Reading",
            categories = listOf(
                CategoryDto(
                    id = "c1",
                    title = "Figures",
                    questions = listOf(
                        QuestionDto(
                            id = "q1",
                            text = "As per the diagram, what is shown?",
                            options = listOf(OptionDto("a", "A cell"), OptionDto("b", "A rock")),
                            correctOptionIds = listOf("a"),
                            explanation = "Cells have organelles.",
                            passageId = "pass-1"
                        )
                    )
                )
            )
        )
        val passages = mapOf(
            "pass-1" to Passage(id = "pass-1", categoryId = "c1", title = "Figure")
            // NOTE: no elements either — only the image rides with the passage.
        )
        // The passage only carries a picture; build it through the writer with
        // an image-carrying Passage so buildFront embeds that <img> above the
        // stem, then read it back.
        val passageWithPicture = passages.getValue("pass-1").copy(image = pngSrc)

        val apkg = apkgOf(paper, passages = mapOf("pass-1" to passageWithPicture))
        val read = AnkiPackageReader.read(apkg)

        assertEquals("the member question's own image stays null (its payload has no image)",
            null, read.file.papers.single().categories.single().questions.single().image)
        assertEquals("the passage keeps its picture for its own block",
            pngSrc, read.file.passages.single().image)
    }

    @Test
    fun aCompletelyEmptyNoteIsStillDropped() {
        // text, image, options, explanation all empty: the front field arrives
        // empty and there is no image to restore — a note with nothing on it is
        // dropped (with the count/warning in the log), never a half-broken
        // question.
        val paper = PaperDto(
            id = "p1",
            title = "Empty",
            categories = listOf(
                CategoryDto(
                    id = "c1",
                    title = "Uh",
                    questions = listOf(
                        QuestionDto(id = "q-blank", text = "", options = emptyList())
                    )
                )
            )
        )
        val read = AnkiPackageReader.read(apkgOf(paper))
        assertTrue(read.file.papers.all { it.categories.all { c -> c.questions.isEmpty() } } ||
            read.file.papers.isEmpty())
        assertTrue("no question may survive a fully empty note",
            read.file.papers.flatMap { it.categories.flatMap { c -> c.questions } }.isEmpty())
    }

    /**
     * A table cell carrying prose, a picture, a formula and a chemical
     * structure must reach the deck as media plus markup: the readable field
     * never carries the data URI, and the payload restores the cell verbatim.
     */
    @Test
    fun aRichTableCellRoundTripKeepsMediaOutOfTheField() {
        val png =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
        val chem = ContentElement.ChemElement(
            smiles = "CCO",
            formula = "C2H6O",
            caption = "ethanol",
            diagram = png
        )
        val cell = "Ethanol <img src=\"$png\"> has <math><mi>x</mi></math> " + chemCellHtml(chem)
        val paper = PaperDto(
            id = "p1",
            title = "Chemistry",
            categories = listOf(
                CategoryDto(
                    id = "c1",
                    title = "Tables",
                    questions = listOf(
                        QuestionDto(
                            id = "q1",
                            text = "Study this table",
                            elements = listOf(ContentElement.TableElement(listOf(listOf(cell)))),
                            options = listOf(OptionDto("a", "Yes")),
                            correctOptionIds = listOf("a")
                        )
                    )
                )
            )
        )

        val apkg = apkgOf(paper)
        val read = AnkiPackageReader.read(apkg)

        assertEquals("every referenced media file must resolve", 0, read.missingMedia)
        val restored = read.file.papers.single().categories.single().questions.single()
        assertEquals(
            listOf(listOf(cell)),
            restored.elements.filterIsInstance<ContentElement.TableElement>().single().rows
        )
        val front = collectionFields(apkg).single().substringBefore("\u001f")
        assertTrue(front, front.contains("<table"))
        assertTrue("the cell keeps its formula markup", front.contains("<math>"))
        assertTrue("the pictures must be media references", front.contains("mcqapp-"))
        assertFalse("no data URI may be written as text", front.contains("data:"))
        assertFalse(front.contains("base64"))
    }

    /**
     * A bare MathLive fragment stored by the buggy editor build must reach the
     * deck as a real `<math>` block (the writer repairs it through the shared
     * cell grammar), and the payload must hand the stored cell back unchanged
     * so a re-export/re-import is stable.
     */
    @Test
    fun aBareMathLiveFragmentCellExportsMathAndRoundTripsStably() {
        val bare = "<mrow><msup><mi>x</mi><mn>2</mn></msup></mrow>"
        val cell = "Find $bare here"
        val paper = PaperDto(
            id = "p1",
            title = "Math",
            categories = listOf(
                CategoryDto(
                    id = "c1",
                    title = "Tables",
                    questions = listOf(
                        QuestionDto(
                            id = "q1",
                            text = "Study this table",
                            elements = listOf(ContentElement.TableElement(listOf(listOf(cell)))),
                            options = listOf(OptionDto("a", "Yes")),
                            correctOptionIds = listOf("a")
                        )
                    )
                )
            )
        )

        val apkg = apkgOf(paper)
        val read = AnkiPackageReader.read(apkg)

        assertEquals("every referenced media file must resolve", 0, read.missingMedia)
        val restored = read.file.papers.single().categories.single().questions.single()
        assertEquals(
            "the payload returns the stored cell unchanged",
            listOf(listOf(cell)),
            restored.elements.filterIsInstance<ContentElement.TableElement>().single().rows
        )
        val front = collectionFields(apkg).single().substringBefore("\u001f")
        assertTrue(front, front.contains("<table"))
        assertTrue("the deck carries a real formula: $front", front.contains("<math><mrow>"))
        assertFalse("no escaped tag text: $front",
            front.contains("&lt;mrow") || front.contains("&lt;msup"))
        assertFalse("no visible marker: $front", front.contains("[formula]"))
    }

    /**
     * Anki's tag field is space-delimited, so a multi-word tag is exported
     * hyphenated ("machine learning" -> "machine-learning") while the hidden
     * `mcqapp` payload keeps the original. The reader merged the two lists with
     * an exact `.distinct()`, and the folded identity [com.mcqapp.domain.TagNormalizer.fold]
     * cannot equate them either (it only trims and lowercases), so the round
     * trip returned TWO tags for one stored tag. The merge now groups on the
     * writer's own transform — whitespace runs become one hyphen, and nothing
     * else — and lets the payload, the list the export wrote, win. Two stored
     * tags that differ by a hyphen without whitespace stay distinct
     * (see [hyphenatedAndUnhyphenatedTagsStayDistinct]).
     */
    @Test
    fun aMultiWordTagRoundTripsAsOneTag() {
        val paper = PaperDto(
            id = "p1",
            title = "CS",
            categories = listOf(
                CategoryDto(
                    id = "c1",
                    title = "ML",
                    questions = listOf(
                        QuestionDto(
                            id = "q1",
                            text = "What is supervised learning?",
                            options = listOf(OptionDto("a", "Labelled data"), OptionDto("b", "None")),
                            correctOptionIds = listOf("a"),
                            explanation = "Learning from labelled examples.",
                            tags = listOf("machine learning")
                        )
                    )
                )
            )
        )

        // The note's own tag column really does carry the hyphenated spelling,
        // which is what the merge has to collapse.
        val noteTagColumn = collectionNoteTags(apkgOf(paper)).single()
        assertTrue("the deck publishes the hyphenated form: $noteTagColumn", noteTagColumn.contains("machine-learning"))
        assertFalse("the payload spelling stays out of the note: $noteTagColumn", noteTagColumn.contains("machine learning"))

        val q = AnkiPackageReader.read(apkgOf(paper))
            .file.papers.single().categories.single().questions.single()
        assertEquals(listOf("machine learning"), q.tags)
        assertFalse(
            "the hyphenated twin must not come back as a second tag: ${q.tags}",
            q.tags.contains("machine-learning")
        )
    }

    /**
     * The merge keys on the writer's own transform — whitespace runs become
     * one hyphen — and on nothing else, so two stored tags that differ only by
     * a hyphen stay two tags. An identity that stripped hyphens as well would
     * merge "well-known" and "wellknown" into one and lose a tag a plain
     * `.distinct()` never lost.
     */
    @Test
    fun hyphenatedAndUnhyphenatedTagsStayDistinct() {
        val paper = PaperDto(
            id = "p1",
            title = "Words",
            categories = listOf(
                CategoryDto(
                    id = "c1",
                    title = "Vocabulary",
                    questions = listOf(
                        QuestionDto(
                            id = "q1",
                            text = "Pick the well-known one.",
                            options = listOf(OptionDto("a", "Yes"), OptionDto("b", "No")),
                            correctOptionIds = listOf("a"),
                            explanation = "A famous one.",
                            // Two tags that differ only by a hyphen.
                            tags = listOf("well-known", "wellknown")
                        )
                    )
                )
            )
        )

        // The writer's transform touches only whitespace, so both spellings
        // reach the note field unchanged.
        val noteTagColumn = collectionNoteTags(apkgOf(paper)).single()
        assertTrue("the note publishes both: $noteTagColumn", noteTagColumn.contains("well-known"))
        assertTrue("the note publishes both: $noteTagColumn", noteTagColumn.contains("wellknown"))

        val q = AnkiPackageReader.read(apkgOf(paper))
            .file.papers.single().categories.single().questions.single()
        assertEquals(listOf("well-known", "wellknown"), q.tags)
    }

    /** The `tags` column of every note in the written package. */
    private fun collectionNoteTags(apkg: ByteArray): List<String> {
        val collection = ZipInputStream(apkg.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && entry.name != "collection.anki2") entry = zip.nextEntry
            entry?.let { zip.readBytes() } ?: throw AssertionError("no collection.anki2")
        }
        val file = File.createTempFile("apkg-roundtrip-tags", ".anki2")
        file.writeBytes(collection)
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            val tags = mutableListOf<String>()
            db.rawQuery("select tags from notes order by id", null).use { c ->
                while (c.moveToNext()) tags += c.getString(0)
            }
            return tags
        } finally {
            db.close()
            file.delete()
        }
    }

    private fun collectionSortFields(apkg: ByteArray): List<String> {
        val collection = ZipInputStream(apkg.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null && entry.name != "collection.anki2") entry = zip.nextEntry
            entry?.let { zip.readBytes() } ?: throw AssertionError("no collection.anki2")
        }
        val file = File.createTempFile("apkg-roundtrip-sfld", ".anki2")
        file.writeBytes(collection)
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            val fields = mutableListOf<String>()
            db.rawQuery("select sfld from notes order by id", null).use { c ->
                while (c.moveToNext()) fields += c.getString(0)
            }
            return fields
        } finally {
            db.close()
            file.delete()
        }
    }
}
