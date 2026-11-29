package com.mcqapp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.mcqapp.data.docx.childElements
import com.mcqapp.data.docx.escapeXmlText
import com.mcqapp.data.docx.parseDocx
import com.mcqapp.data.docx.parseXml
import com.mcqapp.data.export.MCQAPP_DOCX_NS
import com.mcqapp.data.export.chemElementText
import com.mcqapp.data.export.sha256Hex
import com.mcqapp.data.io.CardContent
import com.mcqapp.data.io.CategoryDto
import com.mcqapp.data.io.LegacyParser
import com.mcqapp.data.io.OptionDto
import com.mcqapp.data.io.PaperDto
import com.mcqapp.data.io.PassageDto
import com.mcqapp.data.io.QuestionDto
import com.mcqapp.domain.ContentElement
import com.mcqapp.util.chemCellHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * A pictured reaction's product label is baked into the scheme bitmap for
 * DOCX. Word lays a run that follows an inline drawing on the picture's
 * baseline, so a separate label run always printed at the scheme's
 * bottom-right — visually below it — no matter how much room the line had
 * left.
 *
 * **CI-only: the bake needs real pixels and Robolectric's native graphics
 * runtime does not load on the aarch64 host.** It runs on x86_64 CI, which is
 * authoritative here; [ChemistryExportTest] keeps the plain-JVM fallback shape
 * covered locally.
 *
 * The original scheme still rides in the package as a second, reference-only
 * media entry named by the drawing's extension, so an untouched round trip
 * restores the stored diagram, marks, tags and content fingerprint exactly. A
 * baked picture carries an ASCII trailer after IEND, so a re-save that loses
 * the extension cannot bake the same label twice. A picture that cannot be
 * decoded, or a label too wide to bake, keeps the old shape (picture + label
 * run), which the freshness canon must still accept.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DocxReactionLabelBakeTest {

    private data class Scheme(
        val dataUri: String,
        val bytes: ByteArray,
        val width: Int,
        val height: Int
    )

    /** A real, decodable scheme: white pixels with one dark stroke. */
    private fun schemePng(width: Int = 120, height: Int = 60): Scheme {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        Canvas(bitmap).drawLine(4f, height / 2f, width - 4f, height / 2f, Paint().apply {
            color = Color.BLACK
            strokeWidth = 2f
        })
        val out = ByteArrayOutputStream()
        assertTrue("the fixture picture must encode", bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        bitmap.recycle()
        val raw = out.toByteArray()
        return Scheme(
            "data:image/png;base64," + Base64.getEncoder().encodeToString(raw),
            raw,
            width,
            height
        )
    }

    /**
     * A PNG only in its header: the signature and IHDR pass the writer's
     * validator, but there is no image data, so decoding fails exactly like a
     * corrupt capture. This is also the shape a plain-JVM unit test produces
     * for every diagram (no Android graphics at all).
     */
    private fun undecodablePng(): String {
        val bytes = ByteArray(24)
        byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A).copyInto(bytes, 0)
        'I'.code.toByte().let { bytes[8] = it }
        'H'.code.toByte().let { bytes[9] = it }
        'D'.code.toByte().let { bytes[10] = it }
        'R'.code.toByte().let { bytes[11] = it }
        bytes[19] = 2 // width = 2
        bytes[23] = 2 // height = 2
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes)
    }

    private fun reaction(diagram: String, formula: String = "A") = ContentElement.ChemElement(
        smiles = "O=C1OCCCCC(=O)C1>>",
        formula = formula,
        caption = "LiAlH₄ / ether",
        spoken = "lactone reduced by LiAlH4 and ether",
        diagram = diagram
    )

    private fun molecule(diagram: String) = ContentElement.ChemElement(
        smiles = "c1ccccc1",
        formula = "C6H6",
        caption = "benzene",
        diagram = diagram
    )

    private fun paper(
        element: ContentElement,
        marks: Double = 1.0,
        tags: List<String> = emptyList()
    ): PaperDto = paperOf(
        listOf(ContentElement.TextElement("Identify:"), element),
        marks,
        tags
    )

    private fun paperOf(
        elements: List<ContentElement>,
        marks: Double = 1.0,
        tags: List<String> = emptyList(),
        passageId: String? = null
    ): PaperDto = PaperDto(
        id = "p1",
        title = "Chemistry",
        categories = listOf(
            CategoryDto(
                id = "c1",
                title = "Reactions",
                questions = listOf(
                    QuestionDto(
                        id = "q-reaction",
                        elements = elements,
                        options = listOf(OptionDto(id = "a", text = "Product A")),
                        correctOptionIds = listOf("a"),
                        marks = marks,
                        tags = tags,
                        passageId = passageId
                    )
                )
            )
        )
    )

    private fun cellPaper(
        cell: String,
        marks: Double = 1.0,
        tags: List<String> = emptyList()
    ): PaperDto = paper(ContentElement.TableElement(listOf(listOf(cell))), marks, tags)

    private fun questionOf(paper: PaperDto): QuestionDto =
        paper.categories.single().questions.single()

    /** The paper an untouched export imports as (the payload wins). */
    private fun importedPaper(bytes: ByteArray): PaperDto =
        LegacyParser.parse(parseDocx(bytes).json).papers.single()

    private fun entries(bytes: ByteArray): Map<String, ByteArray> {
        val out = LinkedHashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                out[entry.name] = zip.readBytes()
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return out
    }

    private fun zip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /** A copy of the package with [edit] applied to `word/document.xml`. */
    private fun withDocument(files: Map<String, ByteArray>, edit: (String) -> String): ByteArray {
        val document = files.getValue("word/document.xml").toString(Charsets.UTF_8)
        return zip(files.mapValues { (name, bytes) ->
            if (name == "word/document.xml") edit(document).toByteArray(Charsets.UTF_8) else bytes
        })
    }

    private fun without(files: Map<String, ByteArray>, vararg names: String): ByteArray =
        zip(files.filterKeys { it !in names })

    private fun document(files: Map<String, ByteArray>): String =
        files.getValue("word/document.xml").toString(Charsets.UTF_8)

    private fun media(files: Map<String, ByteArray>): List<ByteArray> =
        files.filterKeys { it.startsWith("word/media/") }.values.toList()

    /** The media entry that is not the stored scheme, i.e. the baked picture. */
    private fun bakedBytes(files: Map<String, ByteArray>, scheme: Scheme): ByteArray =
        media(files).single { !it.contentEquals(scheme.bytes) }

    private fun dataUri(bytes: ByteArray): String =
        "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes)

    private fun labelRun(document: String, label: String = "A"): Boolean =
        Regex("<w:t[^>]*>${Regex.escape(label)}</w:t>").containsMatchIn(document)

    private fun decode(bytes: ByteArray): Bitmap =
        requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) {
            "the embedded picture must decode"
        }

    private fun hasDarkPixelInStrip(bitmap: Bitmap, fromX: Int): Boolean =
        (fromX until bitmap.width).any { x ->
            (0 until bitmap.height).any { y ->
                val pixel = bitmap.getPixel(x, y)
                val luminance = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3
                Color.alpha(pixel) > 0 && luminance < 128
            }
        }

    // ------------------------------------------------------------------
    // XML navigation: a drawing's parts, resolved through the rels part
    // ------------------------------------------------------------------

    private fun parseDocument(files: Map<String, ByteArray>): Element {
        val xml = document(files).toByteArray(Charsets.UTF_8)
        return parseXml(xml, "word/document.xml").documentElement
    }

    private fun descendants(el: Element): List<Element> = buildList {
        for (child in el.childElements()) {
            add(child)
            addAll(descendants(child))
        }
    }

    /** `rId -> target` from `word/_rels/document.xml.rels`. */
    private fun relationships(files: Map<String, ByteArray>): Map<String, String> {
        val doc = parseXml(files.getValue("word/_rels/document.xml.rels"), "rels")
        return descendants(doc.documentElement)
            .filter { it.localName == "Relationship" }
            .associate { it.getAttribute("Id") to it.getAttribute("Target") }
    }

    private fun packagePart(files: Map<String, ByteArray>, target: String): ByteArray =
        files.getValue("word/" + target.trimStart('/'))

    private fun drawingList(files: Map<String, ByteArray>): List<Element> =
        descendants(parseDocument(files)).filter { it.localName == "drawing" }

    private fun elementOf(drawing: Element): Element? =
        descendants(drawing).singleOrNull { it.localName == "extent" }

    private fun extentCx(drawing: Element): Int =
        elementOf(drawing)!!.getAttribute("cx").toInt()

    private fun blipRef(drawing: Element): String =
        descendants(drawing).single { it.localName == "blip" }.getAttribute("r:embed")

    private fun originalRefs(drawing: Element): List<Element> =
        descendants(drawing).filter {
            it.localName == "original" && it.namespaceURI == MCQAPP_DOCX_NS
        }

    private fun embedRef(element: Element): String {
        val q = element.getAttribute("r:embed")
        return if (q.isNotBlank()) q else element.getAttributeNS(
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
            "embed"
        )
    }

    private fun ancestors(el: Element): List<Node> {
        val out = mutableListOf<Node>()
        var node: Node? = el
        while (node != null) {
            out += node
            node = node.parentNode
        }
        return out
    }

    private fun extension(document: String): String =
        Regex("<a:extLst>.*?</a:extLst>", RegexOption.DOT_MATCHES_ALL).find(document)!!.value

    // ------------------------------------------------------------------
    // The baked shape: no run, both parts named, pixels widened
    // ------------------------------------------------------------------

    @Test
    fun aPicturedReactionBodyBakesItsLabelIntoThePicture() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val document = document(files)

        assertFalse(
            "no separate label run may follow the drawing: $document",
            labelRun(document)
        )
        assertTrue(
            "the handles and the label stay in the description",
            document.contains("descr=\"lactone reduced by LiAlH4 and ether A\"")
        )
        assertTrue(
            "the drawing names the original picture it was baked from",
            document.contains("mcqapp:original")
        )

        val media = media(files)
        assertEquals("the baked picture and the scheme it came from", 2, media.size)
        assertTrue(
            "the original scheme still rides in the package",
            media.any { it.contentEquals(scheme.bytes) }
        )
        val picture = decode(bakedBytes(files, scheme))
        assertEquals("the scheme keeps its height", scheme.height, picture.height)
        assertTrue(
            "the label strip widens the picture (${picture.width} > ${scheme.width})",
            picture.width > scheme.width
        )
        assertTrue(
            "the baked label must be visible ink in the added strip",
            hasDarkPixelInStrip(picture, scheme.width)
        )
        picture.recycle()
    }

    @Test
    fun theBakedBodyDrawingResolvesToTheBakedAndStoredParts() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val rels = relationships(files)
        val drawing = drawingList(files).single()
        val blipRid = blipRef(drawing)
        val extension = originalRefs(drawing).single()
        val originalRid = embedRef(extension)

        assertNotEquals("the two parts are distinct relationships", blipRid, originalRid)
        val baked = decode(packagePart(files, rels.getValue(blipRid)))
        assertTrue("the blip points at the wide baked media", baked.width > scheme.width)
        baked.recycle()
        val stored = packagePart(files, rels.getValue(originalRid))
        assertTrue(
            "the extension points at the exact stored scheme",
            stored.contentEquals(scheme.bytes)
        )
        assertEquals(
            "the extension fingerprints the stored scheme",
            sha256Hex(stored),
            extension.getAttribute("originalSha256")
        )
        assertEquals(
            "the extension fingerprints the baked blip",
            sha256Hex(packagePart(files, rels.getValue(blipRid))),
            extension.getAttribute("bakedSha256")
        )
        assertTrue(
            "the extension is nested in this drawing's wp:docPr",
            ancestors(extension).any { it is Element && it.localName == "docPr" }
        )
    }

    @Test
    fun theBakedCellDrawingResolvesToTheBakedAndStoredParts() {
        val scheme = schemePng()
        val cell = chemCellHtml(reaction(scheme.dataUri))
        val files = entries(docxOf(cellPaper(cell)))
        val rels = relationships(files)
        val drawing = drawingList(files).single()
        val blipRid = blipRef(drawing)
        val extension = originalRefs(drawing).single()
        val originalRid = embedRef(extension)

        assertNotEquals("the two cell parts are distinct relationships", blipRid, originalRid)
        val baked = decode(packagePart(files, rels.getValue(blipRid)))
        assertTrue("the cell blip points at the wide baked media", baked.width > scheme.width)
        baked.recycle()
        val stored = packagePart(files, rels.getValue(originalRid))
        assertTrue(
            "the cell extension points at the exact stored scheme",
            stored.contentEquals(scheme.bytes)
        )
        assertEquals(sha256Hex(stored), extension.getAttribute("originalSha256"))
        assertEquals(
            sha256Hex(packagePart(files, rels.getValue(blipRid))),
            extension.getAttribute("bakedSha256")
        )
        assertTrue(
            "the cell extension is nested in that drawing's wp:docPr",
            ancestors(extension).any { it is Element && it.localName == "docPr" }
        )
    }

    @Test
    fun aPicturedReactionCellBakesItsLabelAndStaysFresh() {
        val scheme = schemePng()
        val cell = chemCellHtml(reaction(scheme.dataUri))
        val original = cellPaper(cell, marks = 2.5, tags = listOf("organic", "reaction"))
        val files = entries(docxOf(original))

        assertFalse("no separate cell label run: ${document(files)}", labelRun(document(files)))
        assertEquals("the baked cell picture and the scheme it came from",
            2, media(files).size)
        val picture = decode(bakedBytes(files, scheme))
        assertEquals(scheme.height, picture.height)
        assertTrue("the cell label widens the picture", picture.width > scheme.width)
        assertTrue(
            "the baked cell label must be visible ink",
            hasDarkPixelInStrip(picture, scheme.width)
        )
        picture.recycle()

        val parsed = parseDocx(docxOf(original))
        assertTrue("an untouched reaction cell must stay fresh: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        val restoredRows = restored.elements
            .filterIsInstance<ContentElement.TableElement>().single().rows
        assertEquals("the stored cell, raster included, must round-trip exactly",
            listOf(listOf(cell)), restoredRows)
        assertEquals(2.5, restored.marks, 0.0)
        assertEquals(listOf("organic", "reaction"), restored.tags)
        assertEquals(CardContent.of(questionOf(original)), CardContent.of(restored))
    }

    @Test
    fun aBakedReactionBodyStaysFreshAndKeepsTheStoredScheme() {
        val scheme = schemePng()
        val original = paper(reaction(scheme.dataUri), marks = 2.5, tags = listOf("organic", "reaction"))
        val parsed = parseDocx(docxOf(original))

        assertTrue("an untouched export must not look edited: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        val element = restored.elements.filterIsInstance<ContentElement.ChemElement>().single()
        assertEquals("the importer reads the stored scheme, not the baked copy",
            scheme.dataUri, element.diagram)
        assertEquals("marks must survive", 2.5, restored.marks, 0.0)
        assertEquals(listOf("organic", "reaction"), restored.tags)
        assertEquals(
            "the content fingerprint must not move",
            CardContent.of(questionOf(original)),
            CardContent.of(restored)
        )
    }

    /**
     * One field can mix both label shapes: a reaction whose PNG bakes and one
     * whose corrupt PNG keeps the label run. The label is normalised away on
     * both sides, so the field must still read as unedited — the old uniform
     * canon variants matched neither shape and dropped the payload.
     */
    @Test
    fun aBakedAndAFallbackReactionInOneFieldStayFresh() {
        val elements = mixedReactionField()
        val original = paperOf(elements, marks = 2.5, tags = listOf("organic", "reaction"))
        val parsed = parseDocx(docxOf(original))

        assertTrue("a mixed baked/fallback field must stay fresh: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        val schemes = restored.elements.filterIsInstance<ContentElement.ChemElement>()
        assertEquals("both structures survive", 2, schemes.size)
        assertEquals(2.5, restored.marks, 0.0)
        assertEquals(listOf("organic", "reaction"), restored.tags)
        assertEquals(
            "the content fingerprint must not move",
            CardContent.of(questionOf(original)),
            CardContent.of(restored)
        )
    }

    @Test
    fun aBakedAndAFallbackReactionInAPassageStayFresh() {
        val elements = mixedReactionField()
        val passage = PassageDto(
            id = "ps-mixed",
            title = "Mixed schemes",
            elements = elements
        )
        val original = paperOf(
            listOf(ContentElement.TextElement("Using the passage, name the product.")),
            marks = 2.5,
            tags = listOf("passage"),
            passageId = passage.id
        )
        val parsed = parseDocx(docxOf(original, listOf(passage)))

        assertTrue("a mixed baked/fallback passage must stay fresh: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val file = LegacyParser.parse(parsed.json)
        val restored = questionOf(file.papers.single())
        assertEquals(2.5, restored.marks, 0.0)
        assertEquals(listOf("passage"), restored.tags)
        val restoredPassage = file.passages.single()
        assertEquals("the passage keeps both structures", elements, restoredPassage.elements)
        assertEquals(
            "the passage fingerprint must not move",
            CardContent.of(passage),
            CardContent.of(restoredPassage)
        )
    }

    /**
     * The reader drops only the run the writer marked as the label. Prose that
     * merely starts with the label's characters is a different run and must
     * survive verbatim.
     */
    @Test
    fun trailingProseAfterABakedReactionStaysFresh() {
        val scheme = schemePng()
        val elements = listOf(
            ContentElement.TextElement("Identify the product:"),
            reaction(scheme.dataUri),
            ContentElement.TextElement("Aqueous layer gives the alcohol.")
        )
        val original = paperOf(elements, marks = 2.5, tags = listOf("organic"))
        val parsed = parseDocx(docxOf(original))

        assertTrue("prose after the scheme must not read as an edit: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertTrue(
            "the tail text survives in full",
            restored.elements.filterIsInstance<ContentElement.TextElement>()
                .any { it.text.contains("Aqueous layer gives the alcohol.") }
        )
        assertEquals(2.5, restored.marks, 0.0)
        assertEquals(listOf("organic"), restored.tags)
        assertEquals(CardContent.of(questionOf(original)), CardContent.of(restored))
    }

    @Test
    fun trailingProseAroundAReactionCellStaysFresh() {
        val scheme = schemePng()
        val cell = "Lead " + chemCellHtml(reaction(scheme.dataUri)) + " tail"
        val original = cellPaper(cell, marks = 2.5)
        val parsed = parseDocx(docxOf(original))

        assertTrue("prose around a cell scheme must not read as an edit: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertEquals(
            "the stored cell, marker and prose included, round-trips",
            listOf(listOf(cell)),
            restored.elements.filterIsInstance<ContentElement.TableElement>().single().rows
        )
        assertEquals(2.5, restored.marks, 0.0)
        assertEquals(CardContent.of(questionOf(original)), CardContent.of(restored))
    }

    /**
     * A field with a formula flows inline, so the reaction, its marked label
     * run and the prose after it share one paragraph; the drop is by exact run,
     * not by text prefix.
     */
    @Test
    fun trailingProseInAnInlineFieldStaysFresh() {
        val scheme = schemePng()
        val elements = listOf(
            ContentElement.TextElement("Identify "),
            ContentElement.MathElement("<math><mi>x</mi></math>"),
            reaction(scheme.dataUri),
            ContentElement.TextElement("Aqueous layer gives the alcohol.")
        )
        val original = paperOf(elements, marks = 2.5)
        val parsed = parseDocx(docxOf(original))

        assertTrue("inline prose after the scheme must not read as an edit: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertTrue(
            "the inline tail survives in full",
            restored.elements.filterIsInstance<ContentElement.TextElement>()
                .any { it.text.contains("Aqueous layer gives the alcohol.") }
        )
        assertEquals(CardContent.of(questionOf(original)), CardContent.of(restored))
    }

    @Test
    fun trailingProseAfterAFallbackReactionStaysFresh() {
        val elements = listOf(
            ContentElement.TextElement("Identify the product:"),
            reaction(undecodablePng()),
            ContentElement.TextElement("Aqueous layer gives the alcohol.")
        )
        val original = paperOf(elements, marks = 2.5, tags = listOf("fallback"))
        val parsed = parseDocx(docxOf(original))

        assertTrue("the exact label run must be dropped, not the prose: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertTrue(
            "the fallback tail survives in full",
            restored.elements.filterIsInstance<ContentElement.TextElement>()
                .any { it.text.contains("Aqueous layer gives the alcohol.") }
        )
        assertEquals(2.5, restored.marks, 0.0)
        assertEquals(listOf("fallback"), restored.tags)
        assertEquals(CardContent.of(questionOf(original)), CardContent.of(restored))
    }

    /**
     * A cell label run shares the paragraph with the prose right after it, with
     * no space and a prose run that itself starts with the label characters.
     */
    @Test
    fun aCellLabelRunDoesNotEatFollowingProse() {
        val cell = chemCellHtml(reaction(undecodablePng())) + "A later sentence."
        val original = cellPaper(cell, marks = 2.5)
        val parsed = parseDocx(docxOf(original))

        assertTrue("the cell label run must not eat the prose: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertEquals(
            "the stored cell, label run and prose included, round-trips",
            listOf(listOf(cell)),
            restored.elements.filterIsInstance<ContentElement.TableElement>().single().rows
        )
        assertEquals(2.5, restored.marks, 0.0)
        assertEquals(CardContent.of(questionOf(original)), CardContent.of(restored))
    }

    /**
     * A formula between the picture and the text ends any label association:
     * the reader clears the pending label, so the run after the formula is
     * never treated as the label even when it starts with its characters.
     * This is the baked shape (no label run); the fallback variant below has a
     * marked label run.
     */
    @Test
    fun aFormulaAfterABakedReactionDoesNotEatTheFollowingProse() {
        val scheme = schemePng()
        val cell = chemCellHtml(reaction(scheme.dataUri)) +
            "<math><mi>x</mi></math>A later sentence."
        val original = cellPaper(cell)
        val parsed = parseDocx(docxOf(original))

        assertTrue("prose after a formula must survive: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertEquals(
            "the stored cell after the formula round-trips",
            listOf(listOf(cell)),
            restored.elements.filterIsInstance<ContentElement.TableElement>().single().rows
        )
        assertEquals(CardContent.of(questionOf(original)), CardContent.of(restored))
    }

    /**
     * The fallback shape has a marked label run; a formula before the prose
     * must not leave the label pending for it.
     */
    @Test
    fun aFormulaAfterAFallbackReactionDoesNotEatTheFollowingProse() {
        val cell = chemCellHtml(reaction(undecodablePng())) +
            "<math><mi>x</mi></math>A later sentence."
        val original = cellPaper(cell)
        val parsed = parseDocx(docxOf(original))

        assertTrue("prose after a formula must survive the marked label: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertEquals(
            "the stored cell after the formula round-trips",
            listOf(listOf(cell)),
            restored.elements.filterIsInstance<ContentElement.TableElement>().single().rows
        )
        assertEquals(CardContent.of(questionOf(original)), CardContent.of(restored))
    }

    /**
     * Exercises the formula's pending-label clear directly: with the marked
     * label run removed (as a Word edit can), the drawing's label is still
     * pending when the formula is met. The run after the formula is exactly the
     * label text, so a missing clear would eat it and read stale.
     */
    @Test
    fun aFormulaClearsAPendingLabelEvenWithoutItsRun() {
        val cell = chemCellHtml(reaction(undecodablePng())) +
            "<math><mi>x</mi></math>A"
        val original = cellPaper(cell)
        val files = entries(docxOf(original))
        val withoutRun = withDocument(files) {
            it.replaceFirst(
                Regex(
                    "(</w:drawing></w:r>)<w:r><w:t xml:space=\"preserve\">A</w:t></w:r>"
                ),
                "$1"
            )
        }

        val parsed = parseDocx(withoutRun)
        assertTrue("the formula must clear the pending label: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertEquals(
            "the exact-label prose after the formula survives",
            listOf(listOf(cell)),
            restored.elements.filterIsInstance<ContentElement.TableElement>().single().rows
        )
    }

    /**
     * The pre-marker shape: a generated fallback DOCX whose `mcqapp:label`
     * extension is removed (an intermediate build, or Word dropping the
     * extension). Nothing identifies the label run, so it is ordinary visible
     * text: parsing must not crash, the payload must read stale, and the
     * visible body — label run included — must win with only the payload
     * metadata resetting.
     */
    @Test
    fun aPreMarkerLabelRunReadsAsVisibleTextAndStale() {
        val elements = listOf(
            ContentElement.TextElement("Identify the product:"),
            reaction(undecodablePng()),
            ContentElement.TextElement("Aqueous layer gives the alcohol.")
        )
        val original = paperOf(elements, marks = 2.5, tags = listOf("fallback"))
        val files = entries(docxOf(original))
        val unmarked = withDocument(files) {
            it.replace(Regex("<a:ext[^>]*><mcqapp:label[^>]*/></a:ext>"), "")
        }

        val parsed = parseDocx(unmarked)
        assertTrue(
            "the unmarked label run cannot be identified, so the payload is stale: " +
                "${parsed.warnings}",
            parsed.warnings.any { it.contains("out of date") }
        )
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertTrue(
            "the picture is still imported",
            restored.elements.any { it is ContentElement.ImageElement }
        )
        val visibleText = restored.elements.filterIsInstance<ContentElement.TextElement>()
            .joinToString(" ") { it.text }
        assertTrue("the label run is ordinary visible text now", visibleText.contains("A"))
        assertTrue(
            "the prose survives",
            visibleText.contains("Aqueous layer gives the alcohol.")
        )
        // Only the payload metadata resets; the visible content wins.
        assertEquals(1.0, restored.marks, 0.0)
        assertTrue("the payload tags reset with the payload", restored.tags.isEmpty())
    }

    @Test
    fun aWordEditToTheTailAfterALabelStillReadsStale() {
        val scheme = schemePng()
        val original = paperOf(
            listOf(
                ContentElement.TextElement("Identify the product:"),
                reaction(scheme.dataUri),
                ContentElement.TextElement("Aqueous layer gives the alcohol.")
            )
        )
        val edited = withDocument(entries(docxOf(original))) {
            it.replace("Aqueous layer gives the alcohol.", "Aqueous layer gives the ketone.")
        }

        val parsed = parseDocx(edited)
        assertTrue(
            "a changed tail is an edit: ${parsed.warnings}",
            parsed.warnings.any { it.contains("out of date") }
        )
    }

    /** A good scheme and a corrupt one, both reactions with labels. */
    private fun mixedReactionField(): List<ContentElement> {
        val good = schemePng()
        return listOf(
            ContentElement.TextElement("Identify:"),
            reaction(good.dataUri, formula = "A"),
            reaction(undecodablePng(), formula = "B")
        )
    }

    // ------------------------------------------------------------------
    // Sizing: the labelled picture grows, then respects the line/cell clamp
    // ------------------------------------------------------------------

    @Test
    fun theBakedBodyPictureGrowsByItsLabelAndStaysOnTheLine() {
        val scheme = schemePng(300, 150)
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val labelledCx = extentCx(drawingList(files).single())
        val plainCx = extentCx(
            drawingList(entries(docxOf(paper(reaction(scheme.dataUri).copy(formula = ""))))).single()
        )

        assertTrue(
            "the labelled picture (${labelledCx}) must be wider than the plain one ($plainCx)",
            labelledCx > plainCx
        )
        val picture = decode(bakedBytes(files, scheme))
        assertEquals(
            "the extent is the baked bitmap's own width at 96 dpi",
            picture.width * 9525,
            labelledCx
        )
        picture.recycle()
        assertTrue("the labelled picture stays on the body line", labelledCx <= 5_486_400)
    }

    @Test
    fun theBakedCellPictureRespectsTheCellClamp() {
        // Wider than the cell clamp, so the whole labelled drawing is clamped.
        val scheme = schemePng(1200, 300)
        val cell = chemCellHtml(reaction(scheme.dataUri))
        val files = entries(docxOf(cellPaper(cell)))
        val document = document(files)
        val drawing = drawingList(files).single()

        val grid = Regex("<w:gridCol w:w=\"(\\d+)\"/>").find(document)!!.groupValues[1].toInt()
        val cellMaxCx = (grid - 240) * 635
        assertEquals(
            "the labelled cell picture is clamped to its column, not left to be clipped",
            cellMaxCx,
            extentCx(drawing)
        )
        val picture = decode(bakedBytes(files, scheme))
        assertTrue("the label is still in the clamped picture", picture.width > scheme.width)
        picture.recycle()
    }

    // ------------------------------------------------------------------
    // Re-export: the bake happens exactly once
    // ------------------------------------------------------------------

    @Test
    fun aSecondBodyExportDoesNotBakeTheLabelAgain() {
        val scheme = schemePng()
        val first = entries(docxOf(paper(reaction(scheme.dataUri), marks = 2.5)))
        val firstPicture = decode(bakedBytes(first, scheme))
        val imported = importedPaper(docxOf(paper(reaction(scheme.dataUri), marks = 2.5)))

        val second = entries(docxOf(imported))
        assertEquals("the re-export still stores the scheme and its baked copy",
            2, media(second).size)
        assertEquals("one original-picture extension", 1, originalRefsIn(second).size)
        val secondPicture = decode(bakedBytes(second, scheme))
        assertEquals("the strip width must not grow on a re-export",
            firstPicture.width, secondPicture.width)
        firstPicture.recycle()
        secondPicture.recycle()
    }

    @Test
    fun aSecondCellExportDoesNotBakeTheLabelAgain() {
        val scheme = schemePng()
        val cell = chemCellHtml(reaction(scheme.dataUri))
        val first = entries(docxOf(cellPaper(cell, marks = 2.5)))
        val firstPicture = decode(bakedBytes(first, scheme))
        val imported = importedPaper(docxOf(cellPaper(cell, marks = 2.5)))

        val second = entries(docxOf(imported))
        assertEquals(2, media(second).size)
        assertEquals(1, originalRefsIn(second).size)
        val secondPicture = decode(bakedBytes(second, scheme))
        assertEquals("the cell strip width must not grow on a re-export",
            firstPicture.width, secondPicture.width)
        firstPicture.recycle()
        secondPicture.recycle()
    }

    private fun originalRefsIn(files: Map<String, ByteArray>): List<Element> =
        drawingList(files).flatMap(::originalRefs)

    /**
     * A re-save that drops the extension must not make the next export draw the
     * label again: the baked picture's IEND trailer says it already carries the
     * label, so the importer stores it as-is and the re-export embeds the same
     * bytes (one label, no second strip).
     */
    @Test
    fun aBodyReSaveThatDropsTheExtensionNeverBakesAgain() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val bakedBytes = bakedBytes(files, scheme)
        val reSaved = withDocument(files) {
            it.replace(extension(it), "")
        }

        val parsed = parseDocx(reSaved)
        assertTrue("the blip is used when the extension is gone: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val imported = LegacyParser.parse(parsed.json).papers.single()
        val image = questionOf(imported).elements
            .filterIsInstance<ContentElement.ImageElement>().single()
        assertEquals("the import keeps the baked blip", dataUri(bakedBytes), image.src)

        val reExported = entries(docxOf(imported))
        assertEquals("the re-export embeds exactly one picture", 1, media(reExported).size)
        assertTrue("no new strip is appended",
            media(reExported).single().contentEquals(bakedBytes))
        assertFalse("no extension appears for an already-baked picture",
            document(reExported).contains("mcqapp:original"))
    }

    @Test
    fun aCellReSaveThatDropsTheExtensionNeverBakesAgain() {
        val scheme = schemePng()
        val cell = chemCellHtml(reaction(scheme.dataUri))
        val files = entries(docxOf(cellPaper(cell)))
        val bakedBytes = bakedBytes(files, scheme)
        val reSaved = withDocument(files) {
            it.replace(extension(it), "")
        }

        val parsed = parseDocx(reSaved)
        // The cell canon compares picture hashes, so dropping the original
        // makes the payload stale and the visible cell wins — the baked blip
        // (with its label) is what survives. What matters is that the export
        // after it does not bake the label a second time.
        val imported = LegacyParser.parse(parsed.json).papers.single()
        val restoredCell = questionOf(imported).elements
            .filterIsInstance<ContentElement.TableElement>().single().rows.single().single()
        assertTrue("the imported cell keeps the baked blip",
            restoredCell.contains(dataUri(bakedBytes)))

        val reExported = entries(docxOf(imported))
        assertEquals(1, media(reExported).size)
        assertTrue("no new cell strip is appended",
            media(reExported).single().contentEquals(bakedBytes))
    }

    /**
     * The same guard at the element level: a ChemElement whose diagram is
     * already a baked picture carries the trailer, so the writer draws no label
     * run, adds no extension and embeds the bytes unchanged.
     */
    @Test
    fun anAlreadyBakedDiagramIsNeverBakedTwice() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val baked = bakedBytes(files, scheme)

        val again = entries(docxOf(paper(reaction(dataUri(baked)))))
        assertFalse("the label is already in the pixels", labelRun(document(again)))
        assertEquals("one picture, no extra original", 1, media(again).size)
        assertTrue(media(again).single().contentEquals(baked))
        assertFalse(document(again).contains("mcqapp:original"))
        assertTrue(
            "the existing trailer identifies the picture as baked",
            String(baked, Charsets.ISO_8859_1).contains("\nMCQAPP-BAKED-LABEL:")
        )
    }

    /**
     * A stored baked label is frozen in the pixels. If the element's label has
     * since changed, the writer must not bake a second label on top: it keeps
     * the picture and prints the current label as a run, the pre-bake shape.
     */
    @Test
    fun aChangedLabelOverAStoredBakedPictureKeepsTheRunShape() {
        val scheme = schemePng()
        val first = entries(docxOf(paper(reaction(scheme.dataUri, formula = "A"))))
        val baked = bakedBytes(first, scheme)

        val again = entries(docxOf(paper(reaction(dataUri(baked), formula = "B"))))
        assertTrue("the current label prints as a run", labelRun(document(again), "B"))
        assertEquals("the frozen picture is embedded unchanged", 1, media(again).size)
        assertTrue(media(again).single().contentEquals(baked))
        assertFalse(
            "no original-picture extension for an already-baked picture",
            document(again).contains("mcqapp:original")
        )
    }

    // ------------------------------------------------------------------
    // Guard: a label too wide to bake keeps the fallback shape
    // ------------------------------------------------------------------

    @Test
    fun anOverWideLabelKeepsThePicturePlusRunFallback() {
        val scheme = schemePng()
        val wideLabel = "W".repeat(200)
        val files = entries(docxOf(paper(reaction(scheme.dataUri, formula = wideLabel))))
        val document = document(files)

        assertTrue("the over-wide label prints as a run: $document",
            labelRun(document, wideLabel))
        assertEquals("only the unbaked picture is embedded", 1, media(files).size)
        assertTrue("the picture keeps the stored bytes",
            media(files).single().contentEquals(scheme.bytes))
        assertFalse("no extension is written without a bake",
            document.contains("mcqapp:original"))

        // The cell path shares the helper, so it guards the same way.
        val cell = chemCellHtml(reaction(scheme.dataUri, formula = wideLabel))
        val cellFiles = entries(docxOf(cellPaper(cell)))
        assertTrue("the over-wide cell label prints as a run",
            labelRun(document(cellFiles), wideLabel))
        assertEquals("only the unbaked cell picture is embedded", 1, media(cellFiles).size)
        assertFalse(document(cellFiles).contains("mcqapp:original"))
    }

    // ------------------------------------------------------------------
    // Reader: dangling, foreign, malformed and duplicate extensions
    // ------------------------------------------------------------------

    @Test
    fun anExtensionWithoutHashesOrANonImagePartIsNotTrusted() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val baked = dataUri(bakedBytes(files, scheme))

        val noHashes = withDocument(files) {
            it
                .replace(Regex("\\s+originalSha256=\"[0-9a-f]+\""), "")
                .replace(Regex("\\s+bakedSha256=\"[0-9a-f]+\""), "")
        }
        assertEquals(
            "an old extension without hashes is ignored",
            baked,
            questionOf(LegacyParser.parse(parseDocx(noHashes).json).papers.single())
                .elements.filterIsInstance<ContentElement.ImageElement>().single().src
        )

        val nonImage = withDocument(files) {
            it.replace(
                Regex("(<mcqapp:original[^>]*?)r:embed=\"[^\"]*\""),
                "$1r:embed=\"rIdStyles\""
            )
        }
        assertEquals(
            "an extension pointing at a non-image part is ignored",
            baked,
            questionOf(LegacyParser.parse(parseDocx(nonImage).json).papers.single())
                .elements.filterIsInstance<ContentElement.ImageElement>().single().src
        )
    }

    @Test
    fun aDanglingExtensionFallsBackToTheBlip() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val rels = relationships(files)
        val originalTarget = rels.getValue(embedRef(originalRefsIn(files).single()))
        val broken = without(files, "word/" + originalTarget)

        val parsed = parseDocx(broken)
        assertTrue("a dangling extension is not an error: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val image = questionOf(LegacyParser.parse(parsed.json).papers.single())
            .elements.filterIsInstance<ContentElement.ImageElement>().single()
        assertEquals("the blip's bytes are used", dataUri(bakedBytes(files, scheme)), image.src)
    }

    @Test
    fun aPictureWithNoUsablePartWarnsAndIsSkipped() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val rels = relationships(files)
        val drawing = drawingList(files).single()
        val broken = without(
            files,
            "word/" + rels.getValue(blipRef(drawing)),
            "word/" + rels.getValue(embedRef(originalRefs(drawing).single()))
        )

        val parsed = parseDocx(broken)
        assertTrue(
            "a picture with no readable part is reported: ${parsed.warnings}",
            parsed.warnings.any { it.contains("missing file") }
        )
    }

    @Test
    fun aMalformedExtensionIsIgnoredAndTheBlipIsUsed() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val baked = dataUri(bakedBytes(files, scheme))
        val blanked = withDocument(files) {
            it.replace(Regex("(<mcqapp:original[^>]*?)\\s+r:embed=\"[^\"]*\""), "$1")
        }

        val parsed = parseDocx(blanked)
        val image = questionOf(LegacyParser.parse(parsed.json).papers.single())
            .elements.filterIsInstance<ContentElement.ImageElement>().single()
        assertEquals("a blank r:embed is ignored", baked, image.src)
    }

    @Test
    fun anExtensionInAForeignNamespaceIsIgnored() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val baked = dataUri(bakedBytes(files, scheme))
        val foreign = withDocument(files) {
            it.replace(
                "<mcqapp:original",
                "<foreign:original xmlns:foreign=\"urn:example:not-ours\""
            )
        }

        val parsed = parseDocx(foreign)
        val image = questionOf(LegacyParser.parse(parsed.json).papers.single())
            .elements.filterIsInstance<ContentElement.ImageElement>().single()
        assertEquals("a foreign original element is ignored", baked, image.src)
    }

    @Test
    fun duplicateExtensionsResolveToTheFirstInDocumentOrder() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(reaction(scheme.dataUri))))
        val drawing = drawingList(files).single()
        val originalRid = embedRef(originalRefs(drawing).single())
        val blipRid = blipRef(drawing)
        val bakedSha = sha256Hex(bakedBytes(files, scheme))
        val ours = extension(document(files))
        // A second, *valid* extension that names the blip as its "original":
        // if the reader took the last one instead of the first, the visible
        // image would be the baked bytes, not the stored scheme.
        val bakedFirst = ours
            .replace(originalRid, blipRid)
            .replace(
                Regex("originalSha256=\"[0-9a-f]+\""),
                "originalSha256=\"$bakedSha\""
            )
        val duplicated = withDocument(files) {
            it.replaceFirst(ours, bakedFirst + ours)
        }

        val parsed = parseDocx(duplicated)
        val image = questionOf(LegacyParser.parse(parsed.json).papers.single())
            .elements.filterIsInstance<ContentElement.ImageElement>().single()
        assertEquals(
            "the first extension in document order wins",
            dataUri(bakedBytes(files, scheme)),
            image.src
        )
    }

    /**
     * Word's "Change Picture" keeps `wp:docPr`, so the extension survives a
     * replacement. The stored hashes make the stale reference detectable: the
     * blip no longer fingerprints as `bakedSha256`, the original is not
     * trusted, and the user's new picture is what the import keeps.
     */
    @Test
    fun aChangedBodyPictureWinsOverTheStaleOriginal() {
        val scheme = schemePng()
        val original = paper(reaction(scheme.dataUri))
        val files = entries(docxOf(original))
        val rels = relationships(files)
        val drawing = drawingList(files).single()
        val replacement = schemePng(140, 80).bytes
        val replaced = zip(files.mapValues { (name, bytes) ->
            if (name == "word/" + rels.getValue(blipRef(drawing))) replacement else bytes
        })

        val parsed = parseDocx(replaced)
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        val image = restored.elements.filterIsInstance<ContentElement.ImageElement>().single()
        assertEquals("the user's replacement wins", dataUri(replacement), image.src)
        assertFalse(
            "the stale scheme is never restored",
            restored.elements.filterIsInstance<ContentElement.ChemElement>()
                .any { it.diagram == scheme.dataUri }
        )
        assertNotEquals(
            "the content is no longer the stored scheme",
            CardContent.of(questionOf(original)),
            CardContent.of(restored)
        )
    }

    @Test
    fun aChangedCellPictureMakesThePayloadStale() {
        val scheme = schemePng()
        val files = entries(docxOf(cellPaper(chemCellHtml(reaction(scheme.dataUri)))))
        val rels = relationships(files)
        val drawing = drawingList(files).single()
        val replacement = schemePng(140, 80).bytes
        val replaced = zip(files.mapValues { (name, bytes) ->
            if (name == "word/" + rels.getValue(blipRef(drawing))) replacement else bytes
        })

        val parsed = parseDocx(replaced)
        assertTrue(
            "the cell payload is out of date once its picture changed: ${parsed.warnings}",
            parsed.warnings.any { it.contains("out of date") }
        )
        val restoredCell = questionOf(LegacyParser.parse(parsed.json).papers.single())
            .elements.filterIsInstance<ContentElement.TableElement>().single()
            .rows.single().single()
        assertTrue("the replacement picture survives", restoredCell.contains(dataUri(replacement)))
        assertFalse("the stale scheme is gone", restoredCell.contains(scheme.dataUri))
    }

    // ------------------------------------------------------------------
    // Several structures: distinct pairs, and dedupe of the same pair
    // ------------------------------------------------------------------

    @Test
    fun twoReactionStructuresInOneCellKeepFourPartsAndTwoExtensions() {
        val first = schemePng(120, 60)
        val second = schemePng(160, 80)
        val cell = chemCellHtml(reaction(first.dataUri, formula = "A")) + " " +
            chemCellHtml(reaction(second.dataUri, formula = "B"))
        val original = cellPaper(cell, marks = 2.5, tags = listOf("organic"))

        val files = entries(docxOf(original))
        assertEquals("two structures need two baked and two stored parts",
            4, media(files).size)
        assertEquals("each structure names its original", 2, originalRefsIn(files).size)
        assertTrue("both schemes ride in the package",
            media(files).any { it.contentEquals(first.bytes) } &&
                media(files).any { it.contentEquals(second.bytes) })

        val parsed = parseDocx(docxOf(original))
        assertTrue("two baked cell structures stay fresh: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertEquals(
            "both stored cells, rasters included, round-trip exactly",
            listOf(listOf(cell)),
            restored.elements.filterIsInstance<ContentElement.TableElement>().single().rows
        )
        assertEquals(CardContent.of(questionOf(original)), CardContent.of(restored))
    }

    @Test
    fun theSameSchemeTwiceIsDedupedToOneBakedAndOneStoredPart() {
        val scheme = schemePng()
        val marker = chemCellHtml(reaction(scheme.dataUri))
        val cell = "$marker $marker"
        val files = entries(docxOf(cellPaper(cell)))

        assertEquals("the same picture is stored once in each form", 2, media(files).size)
        val refs = drawingList(files).flatMap(::originalRefs)
        assertEquals("both drawings name their original", 2, refs.size)
        assertEquals(
            "both drawings share the same original relationship",
            1,
            refs.map(::embedRef).distinct().size
        )
        assertEquals(
            "both drawings share the same baked relationship",
            1,
            drawingList(files).map(::blipRef).distinct().size
        )
        val parsed = parseDocx(docxOf(cellPaper(cell)))
        assertTrue("a deduped pair still stays fresh: ${parsed.warnings}",
            parsed.warnings.isEmpty())
    }

    // ------------------------------------------------------------------
    // Fallbacks that need no pixels
    // ------------------------------------------------------------------

    @Test
    fun aPngLessReactionStillPrintsItsHandles() {
        val element = reaction("")
        val files = entries(docxOf(paper(element)))
        val document = document(files)

        assertTrue("no picture is drawn", media(files).isEmpty())
        assertFalse(document.contains("mcqapp:original"))
        assertTrue(
            "the readable handles still print: $document",
            document.contains(escapeXmlText(chemElementText(element)))
        )
        assertFalse("a PNG-less structure emits no label run either", labelRun(document))
    }

    @Test
    fun aMoleculeKeepsItsPictureAndPrintsNoLabel() {
        val scheme = schemePng()
        val files = entries(docxOf(paper(molecule(scheme.dataUri))))
        val document = document(files)

        assertEquals("a molecule's picture is embedded once", 1, media(files).size)
        assertTrue("the molecule's bytes are untouched",
            media(files).single().contentEquals(scheme.bytes))
        assertFalse("a molecule never gets a product label", labelRun(document))
        assertFalse("a molecule is never baked", document.contains("mcqapp:original"))
        assertTrue(document.contains("descr=\"benzene C6H6\""))
    }

    @Test
    fun anUndecodablePictureFallsBackToPicturePlusLabelRun() {
        val broken = undecodablePng()
        val element = reaction(broken)
        val files = entries(docxOf(paper(element, marks = 2.5, tags = listOf("organic"))))
        val document = document(files)

        assertTrue("the fallback keeps the label as a run: $document", labelRun(document))
        assertEquals("only the unbaked picture is embedded", 1, media(files).size)
        assertFalse("there is no baked copy to name", document.contains("mcqapp:original"))
        assertTrue(
            "the handles stay in the description",
            document.contains("descr=\"lactone reduced by LiAlH4 and ether A\"")
        )

        // The legacy shape must still be fresh, not read as a Word edit.
        val parsed = parseDocx(docxOf(paper(element, marks = 2.5, tags = listOf("organic"))))
        assertTrue("the fallback shape must stay fresh: ${parsed.warnings}",
            parsed.warnings.isEmpty())
        val restored = questionOf(LegacyParser.parse(parsed.json).papers.single())
        assertEquals(2.5, restored.marks, 0.0)
        assertEquals(listOf("organic"), restored.tags)
    }

    @Test
    fun anUndecodableCellPictureFallsBackInsideTheCell() {
        val cell = chemCellHtml(reaction(undecodablePng()))
        val files = entries(docxOf(cellPaper(cell)))

        assertTrue("the cell fallback keeps the label as a run: ${document(files)}",
            labelRun(document(files)))
        assertEquals("only the unbaked cell picture is embedded", 1, media(files).size)
        assertFalse(document(files).contains("mcqapp:original"))

        val parsed = parseDocx(docxOf(cellPaper(cell)))
        assertTrue("the fallback cell must stay fresh: ${parsed.warnings}",
            parsed.warnings.isEmpty())
    }
}
