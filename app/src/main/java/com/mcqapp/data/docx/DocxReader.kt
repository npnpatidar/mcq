package com.mcqapp.data.docx

import com.mcqapp.data.export.MCQAPP_DOCX_NS
import com.mcqapp.data.export.sha256Hex
import com.mcqapp.domain.droppedParserMessage
import com.mcqapp.util.Logger
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

internal const val WORD_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
internal const val REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
internal const val DRAWING_MAIN_NS = "http://schemas.openxmlformats.org/drawingml/2006/main"

/** Word's legacy drawing format: `<v:shape><v:imagedata/></v:shape>`. */
internal const val VML_NS = "urn:schemas-microsoft-com:vml"

/** Blocks of the document body in order: text lines or tables. */
internal sealed interface DocxBlock {
    /**
     * A text line. [style] is the paragraph style id (`Heading1`, `Title`,
     * …) when the paragraph carries one — what turns Word headings into the
     * category tree on import.
     */
    data class Para(val html: String, val style: String? = null) : DocxBlock
    data class Table(val rows: List<List<String>>) : DocxBlock
}

internal class DocxRead(
    val blocks: List<DocxBlock>,
    val warnings: MutableList<String> = mutableListOf(),
    /**
     * The raw JSON of the app's hidden payload property (`mcqapp` in
     * `docProps/custom.xml`), when this file was written by the app's own
     * exporter. Word keeps the part on save, so an untouched file restores
     * with full fidelity; Google Docs strips it, and an edited document
     * falls back to the visible markers (checked by the caller).
     */
    val payloadJson: String? = null
)

/**
 * Reads a .docx question bank into paragraph/table blocks with inline
 * HTML (`<strong>`, `<sub>`, `<math>`, `<img src="data:…">`, …).
 *
 * Only what the marker format uses is understood: paragraphs, runs with
 * bold/italic/underline/strike/sub/sup/highlight, line breaks, tables,
 * embedded images and OMML equations. Automatic numbering (`w:numPr`)
 * is ignored — question/option numbers must be literal text, which is
 * what the marker parser splits on.
 */
internal fun readDocx(bytes: ByteArray): DocxRead {
    val warnings = mutableListOf<String>()
    val entries = unzip(bytes)
    val docXml = entries["word/document.xml"]
        ?: throw IllegalArgumentException("Not a Word document: word/document.xml is missing.")
    val doc = parseXml(docXml, "word/document.xml")
    val rels = parseRels(entries["word/_rels/document.xml.rels"])
    val mimes = parseContentTypes(entries["[Content_Types].xml"])
    val reader = BodyReader(entries, rels, mimes, warnings)
    val body = doc.documentElement.childElements().firstOrNull { it.isWord("body") }
        ?: throw IllegalArgumentException("Not a Word document: w:body is missing.")
    val payload = entries["docProps/custom.xml"]?.let { readPayload(it) }
    val blocks = mutableListOf<DocxBlock>()
    for (child in body.childElements()) {
        when {
            child.isWord("p") -> reader.paraHtml(child)?.let {
                blocks.add(DocxBlock.Para(it.html, it.style))
            }
            child.isWord("tbl") -> blocks.add(DocxBlock.Table(reader.tableRows(child)))
            child.isWord("sectPr") -> Unit
            else -> warnings.add(droppedParserMessage(
                "Ignoring an unsupported top-level element <${child.tagName}> — " +
                    "only paragraphs and tables are read."
            ))
        }
    }
    return DocxRead(blocks, warnings, payload)
}

/**
 * The `mcqapp` custom property to its JSON value, or null. Unknown or
 * malformed parts are ignored — a payload is an optimisation, never a
 * requirement, and a broken one must not block the marker path.
 */
private fun readPayload(bytes: ByteArray): String? = try {
    val doc = parseXml(bytes, "docProps/custom.xml")
    val properties = doc.documentElement
    var found: String? = null
    for (property in properties.childElements()) {
        if (property.localName != "property") continue
        if (property.getAttribute("name") != PAYLOAD_PROPERTY) continue
        for (value in property.childElements()) {
            if (value.localName == "lpwstr") found = value.textContent
        }
    }
    found?.takeIf { it.isNotBlank() }
} catch (e: Exception) {
    // A broken hidden payload is a non-fatal degradation: the visible markers
    // still import the bank. It used to vanish without a trace, so an edited
    // or stripped export re-imported with less fidelity and nobody could tell.
    Logger.warnOnce(
        "DOCX",
        "The document's hidden question data could not be read; using the visible markers",
        e
    )
    null
}

internal const val PAYLOAD_PROPERTY = "mcqapp"

private fun Element.isWord(local: String) = namespaceURI == WORD_NS && localName == local

private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
    val out = try {
        // Bounded: counts decompressed bytes so a zip bomb cannot expand
        // without limit. The limit error is rethrown as-is so the user is
        // told the archive was too large, not that it was "not readable".
        com.mcqapp.data.SafeZip.unzip(bytes)
    } catch (e: com.mcqapp.data.ZipLimitException) {
        throw e
    } catch (e: Exception) {
        throw IllegalArgumentException("Not a readable .docx (zip) file: ${e.message}")
    }
    if (out.isEmpty()) throw IllegalArgumentException("Not a readable .docx (zip) file: empty archive.")
    return out
}

internal fun parseXml(bytes: ByteArray, what: String): Document {
    return try {
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = true
        hardenXmlFactory(factory)
        val builder = factory.newDocumentBuilder()
        // The control that actually holds, whatever the parser supports: an
        // external entity resolves to nothing, so a DOCTYPE cannot pull in a
        // local file or a URL no matter how the features below are handled.
        builder.setEntityResolver { _, _ ->
            InputSource(ByteArrayInputStream(ByteArray(0)))
        }
        builder.parse(ByteArrayInputStream(bytes))
    } catch (e: IllegalArgumentException) {
        throw e
    } catch (e: Exception) {
        throw IllegalArgumentException("Not a readable Word part ($what): ${e.message}")
    }
}

/**
 * Turns off every XXE vector this parser understands, best first.
 *
 * Deliberately does **not** reject the file when the strongest feature is
 * unavailable: Android's own `DocumentBuilderFactory` does not implement
 * `disallow-doctype-decl` at all, so requiring it rejected every real `.docx`.
 * Anything recognised is applied, and the caller installs an
 * [org.xml.sax.EntityResolver] that resolves nothing, which covers the rest.
 */
private fun hardenXmlFactory(factory: DocumentBuilderFactory): Int {
    var applied = 0
    applied += setFeature(
        factory,
        "http://apache.org/xml/features/disallow-doctype-decl",
        true
    )
    applied += setFeature(
        factory,
        "http://xml.org/sax/features/external-general-entities",
        false
    )
    applied += setFeature(
        factory,
        "http://xml.org/sax/features/external-parameter-entities",
        false
    )
    applied += setFeature(
        factory,
        "http://apache.org/xml/features/nonvalidating/load-external-dtd",
        false
    )
    applied += setFeature(
        factory,
        "http://javax.xml.XMLConstants/feature/secure-processing",
        true
    )
    try {
        factory.isExpandEntityReferences = false
        applied++
    } catch (e: Exception) {
        Logger.warnOnce("DOCX", "XML hardening: entity expansion could not be disabled", e)
    }
    try {
        factory.isXIncludeAware = false
        applied++
    } catch (e: Exception) {
        Logger.warnOnce("DOCX", "XML hardening: XInclude could not be disabled", e)
    }
    return applied
}

private fun setFeature(factory: DocumentBuilderFactory, name: String, value: Boolean): Int =
    try {
        factory.setFeature(name, value)
        1
    } catch (e: Exception) {
        // Android's parser does not implement some of these features. That is
        // expected and the entity resolver below covers the gap, but a feature
        // failing on a parser that *should* support it is a security-relevant
        // change worth one diagnostic per feature, not a silent `0`.
        Logger.warnOnce("DOCX", "XML hardening feature unavailable: $name", e)
        0
    }

private fun parseRels(xml: ByteArray?): Map<String, String> {
    if (xml == null) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (rel in parseXml(xml, "document.xml.rels").documentElement.childElements()) {
        val id = rel.getAttribute("Id")
        val target = rel.getAttribute("Target")
        if (id.isNotBlank() && target.isNotBlank()) out[id] = target
    }
    return out
}

private fun parseContentTypes(xml: ByteArray?): Map<String, String> {
    if (xml == null) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (part in parseXml(xml, "[Content_Types].xml").documentElement.childElements()) {
        val name = part.getAttribute("PartName")
        val type = part.getAttribute("ContentType")
        if (name.isNotBlank() && type.isNotBlank()) out[name] = type
    }
    return out
}

/** One resolved picture part: its bytes and the target its MIME is read from. */
private class ResolvedImage(val bytes: ByteArray, val target: String)

private class BodyReader(
    private val entries: Map<String, ByteArray>,
    private val rels: Map<String, String>,
    private val contentTypes: Map<String, String>,
    private val warnings: MutableList<String>
) {
    /**
     * The product-label run a drawing just named, waiting for the next run.
     * Dropping it by exact run equality is the only way to tell a label run
     * from prose that starts with the same characters; the writer marks the
     * run on the drawing, and the next non-empty run is checked against it.
     */
    private var pendingLabel: String? = null

    /** A paragraph read to its HTML line plus its paragraph style, if any. */
    internal class ParaRead(val html: String, val style: String?)

    /** Paragraph to an HTML line, or null when it carries no content. */
    fun paraHtml(para: Element): ParaRead? {
        // The paragraph style rides in w:pPr/w:pStyle and may sit anywhere
        // among the paragraph's children; scan for it before rendering runs.
        var style: String? = null
        for (child in para.childElements()) {
            if (!child.isWord("pPr")) continue
            for (prop in child.childElements()) {
                if (prop.isWord("pStyle")) {
                    val value = prop.getAttribute("w:val")
                    if (value.isNotBlank()) style = value
                }
            }
        }
        val sb = StringBuilder()
        var hasContent = false
        for (child in para.childElements()) {
            when {
                child.isWord("r") -> {
                    val (html, content) = runHtml(child, inDel = false)
                    sb.append(html)
                    if (content) hasContent = true
                }
                child.isWord("del") || child.isWord("moveFrom") -> {
                    // An unaccepted (not yet "Accept Revision"-ed) deletion or
                    // move removal. The bank should agree with what Word's
                    // *accepted* document holds — the deletion is not real text
                    // an author would keep — so the runs are refused outright
                    // instead of being struck in. That is a change in
                    // behaviour on one edge (tracked edits are now applied)
                    // tracked by the test at DocxTrackedChangesTest.
                    var dropped = false
                    for (run in child.childElements()) {
                        if (!run.isWord("r")) continue
                        if (runHtml(run, inDel = true).second) dropped = true
                    }
                    if (dropped) {
                        warnings.add(
                            "A tracked change (a deletion) in the document was applied; " +
                                "accept the revisions in Word for the same result."
                        )
                    }
                }
                child.isWord("ins") || child.isWord("moveTo") -> {
                    // Their insertion counterparts, previously nowhere: the
                    // runs fell into the no-content branch and an unaccepted
                    // insertion (a question fixed over Track Changes) was
                    // imported as if it never happened. Unwrapped as plain
                    // content, exactly what Word's accepted document carries.
                    for (run in child.childElements()) {
                        if (!run.isWord("r")) continue
                        val (html, content) = runHtml(run, inDel = false)
                        sb.append(html)
                        if (content) hasContent = true
                    }
                }
                child.isWord("hyperlink") -> {
                    for (run in child.childElements()) {
                        if (!run.isWord("r")) continue
                        val (html, content) = runHtml(run, inDel = false)
                        sb.append(html)
                        if (content) hasContent = true
                    }
                }
                child.isWord("pPr") || child.isWord("bookmarkStart") ||
                    child.isWord("bookmarkEnd") || child.isWord("proofErr") -> Unit
                child.namespaceURI == MATH_NS -> {
                    // A display equation on its own line; a label run can no
                    // longer follow the last drawing once a formula intervenes.
                    pendingLabel = null
                    val math = ommlToMathMl(child, warnings, "equation")
                    if (math != null) {
                        sb.append(math)
                        hasContent = true
                    } else {
                        val linear = ommlLinearText(child)
                        if (linear.isNotBlank()) {
                            sb.append(linear)
                            hasContent = true
                        }
                        warnings.add(
                            "An equation uses unsupported constructs and was kept as plain text — " +
                                "check its question after import."
                        )
                    }
                }
                else -> {
                    // w:fldChar, w:instrText and the like carry no content.
                }
            }
        }
        // A paragraph break ends any drawing's label association, even when
        // this paragraph contributed no content.
        pendingLabel = null
        if (!hasContent) return null
        // Lines never end with stray spaces (pandoc output doesn't either);
        // leading space is kept as authored.
        return ParaRead(sb.toString().trimEnd(), style)
    }

    /**
     * A run to HTML plus whether it contributes visible content (an image
     * or equation counts even though its text is empty).
     */
    private fun runHtml(run: Element, inDel: Boolean): Pair<String, Boolean> {
        // The label a previous drawing named applies to this run only. Consume
        // it up front so a drawing inside this run can name the next run.
        val labelToMatch = pendingLabel
        pendingLabel = null
        val sb = StringBuilder()
        var text = StringBuilder()
        // NOTE: raw text is intentionally NOT entity-escaped (bare & and <
        // stay as-is), mirroring the Python pipeline: our importer and
        // display layer both handle raw symbols, and escaping here would
        // diverge every text hash from pipeline-produced files.
        var content = false
        fun flushText() {
            if (text.isNotEmpty()) {
                sb.append(text.toString())
                content = true
                text = StringBuilder()
            }
        }
        var bold = false
        var italic = false
        var underline = false
        var strike = false
        var sub = false
        var sup = false
        var mark = false
        for (child in run.childElements()) {
            when {
                child.isWord("rPr") -> {
                    for (prop in child.childElements()) {
                        if (!prop.isWord(prop.localName)) continue
                        when (prop.localName) {
                            "b", "bCs" -> if (isOn(prop)) bold = true
                            "i", "iCs" -> if (isOn(prop)) italic = true
                            "u" -> if (prop.getAttribute("w:val").isBlank() ||
                                prop.getAttribute("w:val") != "none"
                            ) {
                                underline = true
                            }
                            "strike", "dstrike" -> if (isOn(prop)) strike = true
                            "vertAlign" -> when (prop.getAttribute("w:val")) {
                                "subscript" -> sub = true
                                "superscript" -> sup = true
                            }
                            "highlight" -> if (prop.getAttribute("w:val").isNotBlank() &&
                                prop.getAttribute("w:val") != "none"
                            ) {
                                mark = true
                            }
                        }
                    }
                }
                child.isWord("t") -> text.append(child.textContent)
                child.isWord("tab") -> text.append(" ")
                child.isWord("br") || child.isWord("cr") -> text.append("\n")
                child.isWord("noBreakHyphen") -> text.append("-")
                child.isWord("sym") -> {
                    child.getAttribute("w:char").toIntOrNull(16)?.let { code ->
                        if (code in 0..0x10FFFF) {
                            text.append(String(Character.toChars(code)))
                        }
                    }
                }
                child.isWord("delText") -> text.append(child.textContent)
                child.isWord("drawing") || child.isWord("pict") -> {
                    flushText()
                    imageTag(child)?.let {
                        sb.append(it)
                        content = true
                    }
                    // The writer marks the run it prints the product label as;
                    // the next run is compared to it exactly.
                    pendingLabel = drawingLabel(child)
                }
                child.namespaceURI == MATH_NS && child.localName == "oMath" -> {
                    flushText()
                    val math = ommlToMathMl(child, warnings, "equation")
                    if (math != null) {
                        sb.append(math)
                    } else {
                        val linear = ommlLinearText(child)
                        if (linear.isNotBlank()) sb.append(linear)
                        warnings.add(
                            "An equation uses unsupported constructs and was kept as plain text — " +
                                "check its question after import."
                        )
                    }
                    content = true
                }
                // w:fldChar, w:instrText, w:rPr handled above, bookmarks: no content.
            }
        }
        flushText()
        // A label run is dropped whole: the writer marked this drawing's label
        // run and the run's text equals it (Word may append whitespace). Prose
        // that merely starts with the label's characters is a different run and
        // stays verbatim.
        if (labelToMatch != null && sb.isNotEmpty() &&
            sb.toString().trimEnd() == labelToMatch.trimEnd()
        ) {
            return "" to false
        }
        var html = sb.toString()
        // Fixed nesting order so output is deterministic.
        if (sub) html = "<sub>$html</sub>"
        if (sup) html = "<sup>$html</sup>"
        if (bold) html = "<strong>$html</strong>"
        if (italic) html = "<em>$html</em>"
        if (underline) html = "<u>$html</u>"
        if (strike) html = "<del>$html</del>"
        if (mark) html = "<mark>$html</mark>"
        if (inDel && html.isNotEmpty()) html = "<del>$html</del>"
        return html to content
    }

    private fun isOn(prop: Element): Boolean {
        val v = prop.getAttribute("w:val")
        return v.isBlank() || (v != "0" && v != "false" && v != "off" && v != "none")
    }

    /** `<img src="data:…">` for an embedded drawing, or null with a warning. */
    private fun imageTag(drawing: Element): String? {
        // w:drawing/wp:inline/a:graphic/a:graphicData/pic:pic/
        // pic:blipFill/a:blip, or VML w:pict/v:shape/v:imagedata. Word's VML
        // namespace is `urn:schemas-microsoft-com:vml` — a path-shaped
        // endsWith("/vml") test never matched it, so a VML picture was skipped
        // before its reference was even looked at.
        //
        // A drawing this app wrote for a label-baked reaction names its
        // original picture in the mcqapp extension: the blip is the rendering
        // Word displays (scheme plus product label), while that entry is the
        // scheme the app stored. The original is preferred only while the
        // extension still describes this drawing: Word's "Change Picture"
        // keeps `wp:docPr`, so the blip's SHA-256 must match `bakedSha256` and
        // the resolved part's must match `originalSha256`; the part must be an
        // image MIME under `word/media/`, and an extension without hashes
        // (anything older, or crafted) is never trusted. Anything that fails
        // leaves the blip — the picture the user actually sees — as the truth.
        //
        // The first extension in document order wins, so duplicates resolve
        // deterministically; a malformed one (no `r:embed`, an id no
        // relationship defines) or one in a foreign namespace is ignored. A
        // dangling extension (relationship present, part missing) falls back
        // to the blip, which is why the warning only fires when no part loads.
        val originalElement = descendants(drawing)
            .firstOrNull { it.localName == "original" && it.namespaceURI == MCQAPP_DOCX_NS }
        val blip = descendants(drawing).firstOrNull {
            (it.localName == "blip" || it.localName == "imagedata") &&
                (it.namespaceURI == DRAWING_MAIN_NS || it.namespaceURI == WORD_NS ||
                    it.namespaceURI == VML_NS || it.namespaceURI?.endsWith("/vml") == true ||
                    it.namespaceURI == null)
        }
        val blipRef = blip?.let {
            // a:blip names its target with r:embed; VML's v:imagedata uses
            // r:id. Both attributes live in the relationships namespace, so
            // only the local name differs — and the NS lookup still finds it
            // when a document binds that namespace to another prefix, since
            // getAttribute is nodeName-based.
            val local = if (it.localName == "imagedata") "id" else "embed"
            embedRef(it, local)
        }
        val blipImage = resolveRelation(blipRef)
        val chosen = (originalElement?.let { trustedOriginal(it, blipImage?.bytes) } ?: blipImage)
        if (chosen == null) {
            if (blipRef.isNullOrBlank()) {
                warnings.add(droppedParserMessage("A picture has no readable image reference and was skipped."))
            } else {
                warnings.add(droppedParserMessage("A picture points at a missing file ($blipRef) and was skipped."))
            }
            return null
        }
        return "<img src=\"data:${mimeFor(chosen.target)};base64," +
            java.util.Base64.getEncoder().encodeToString(chosen.bytes) + "\">"
    }

    /** The relationship id a picture element names with `r:embed` (or VML's `r:id`). */
    private fun embedRef(element: Element, local: String = "embed"): String? {
        val q = element.getAttribute("r:$local")
        val value = if (q.isNotBlank()) q else element.getAttributeNS(REL_NS, local)
        return value.takeIf { it.isNotBlank() }
    }

    /**
     * The bytes [ref] names, resolved through the document relationships (or
     * as a direct target when a file does that). Empty parts count as missing:
     * an empty picture is not a picture.
     */
    private fun resolveRelation(ref: String?): ResolvedImage? {
        if (ref.isNullOrBlank()) return null
        val target = rels[ref] ?: ref
        val bytes = resolveEntry(target)?.takeIf { it.isNotEmpty() } ?: return null
        return ResolvedImage(bytes, target)
    }

    /**
     * The stored scheme an extension names, but only while the extension is
     * still in step with the drawing: hashes present, an image part under
     * `word/media/`, the blip bytes matching `bakedSha256`, and the part's
     * bytes matching `originalSha256`. Null means "use the blip".
     */
    private fun trustedOriginal(element: Element, blipBytes: ByteArray?): ResolvedImage? {
        val blip = blipBytes ?: return null
        val ref = embedRef(element) ?: return null
        // A relationship id, never a bare path: the extension names a part the
        // package's rels describe.
        val target = rels[ref] ?: return null
        val normalised = target.trimStart('/').removePrefix("word/")
        if (!normalised.startsWith("media/") || !mimeFor(target).startsWith("image/")) return null
        val originalSha = element.getAttribute("originalSha256")
        val bakedSha = element.getAttribute("bakedSha256")
        if (originalSha.isBlank() || bakedSha.isBlank()) return null
        if (sha256Hex(blip) != bakedSha) return null
        val original = resolveEntry(target)?.takeIf { it.isNotEmpty() } ?: return null
        if (sha256Hex(original) != originalSha) return null
        return ResolvedImage(original, target)
    }

    /**
     * The product-label run text a drawing names in its mcqapp extension, or
     * null when it prints no label run (the label is baked into the pixels, or
     * there is none). Only this app writes the marker; foreign drawings have
     * no label run to drop. An unmarked label run (an intermediate build, or
     * Word dropping the extension) is ordinary text to the reader and reads
     * stale — the marker is what identifies it; the baked shape needs none.
     */
    private fun drawingLabel(drawing: Element): String? =
        descendants(drawing)
            .firstOrNull { it.localName == "label" && it.namespaceURI == MCQAPP_DOCX_NS }
            ?.getAttribute("value")
            ?.takeIf { it.isNotBlank() }

    private fun descendants(el: Element): Sequence<Element> = sequence {
        for (child in el.childElements()) {
            yield(child)
            yieldAll(descendants(child))
        }
    }

    private fun resolveEntry(target: String): ByteArray? {
        val norm = target.trimStart('/')
        return entries[norm] ?: entries["word/$norm"]
    }

    private fun mimeFor(target: String): String {
        val norm = target.trimStart('/')
        contentTypes["/$norm"] ?: contentTypes["/word/$norm"]?.let { return it }
        contentTypes[norm] ?: contentTypes["word/$norm"]?.let { return it }
        val ext = norm.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "bmp" -> "image/bmp"
            "webp" -> "image/webp"
            "tif", "tiff" -> "image/tiff"
            "svg" -> "image/svg+xml"
            "emf" -> "image/x-emf"
            "wmf" -> "image/x-wmf"
            else -> "application/octet-stream"
        }
    }

    fun tableRows(table: Element): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        for (child in table.childElements()) {
            if (!child.isWord("tr")) continue
            val cells = mutableListOf<String>()
            for (cell in child.childElements()) {
                if (!cell.isWord("tc")) continue
                val parts = mutableListOf<String>()
                for (para in cell.childElements()) {
                    when {
                        para.isWord("p") -> paraHtml(para)?.let { parts.add(it.html) }
                        para.isWord("tbl") -> {
                            // Nested tables cannot travel in a cell string:
                            // flatten with spaces.
                            for (nested in tableRows(para)) parts.add(nested.joinToString(" "))
                        }
                    }
                }
                cells.add(parts.joinToString(" "))
                // A horizontally merged cell spans extra grid columns: pad so
                // the row's later cells keep their columns instead of shifting
                // one left per merge (consolidated_bugs.md G4). Vertical merge
                // (vMerge) needs no padding.
                val span = cell.getAttribute("w:gridSpan").toIntOrNull()?.takeIf { it > 1 } ?: 1
                repeat(span - 1) { cells.add("") }
            }
            rows.add(cells)
        }
        return rows
    }
}

/** Best-effort linear text of an unsupported equation. */
internal fun ommlLinearText(oMath: Element): String {    val sb = StringBuilder()
    fun walk(el: Element) {
        val nodes = el.childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            when (node.nodeType) {
                org.w3c.dom.Node.TEXT_NODE -> sb.append(node.nodeValue)
                org.w3c.dom.Node.ELEMENT_NODE -> walk(node as Element)
            }
        }
    }
    walk(oMath)
    return sb.toString().replace(Regex("\\s+"), " ").trim()
}
