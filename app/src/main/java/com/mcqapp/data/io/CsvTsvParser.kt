package com.mcqapp.data.io

import com.mcqapp.domain.ContentElement
import com.mcqapp.domain.droppedParserMessage

/**
 * A small, hand-written RFC-4180 reader for question banks.
 *
 * The app deliberately has no CSV dependency, so this implements the parts of
 * RFC-4180 that matter for a bank: a quoted field may contain the delimiter,
 * line breaks and doubled quotes (`""`); records end at an unquoted newline;
 * both `\n` and `\r\n` (and a bare `\r`) are accepted. A leading UTF-8 BOM is
 * stripped. Delimiter is chosen from the header: comma, tab or semicolon,
 * counted outside quotes. See [detectDelimiter] for the tie rule.
 *
 * See https://www.rfc-editor.org/rfc/rfc4180 (fields, quoting, CRLF).
 */
object CsvTsvParser {

    /** Column order when the file has no header row. */
    val DEFAULT_COLUMNS = listOf(
        "question", "a", "b", "c", "d", "answer", "explanation", "tags"
    )

    data class Result(
        val file: McqFileDto,
        /** Row-level, already-human warnings (1-based row numbers). */
        val warnings: List<String>,
        val skippedRows: Int
    )

    /**
     * Whether [text] looks like a bank of this format rather than JSON, with
     * comma, tab or semicolon as its separator. A single well-formed row with
     * a question and an answer is enough.
     */
    fun looksLikeCsvTsv(text: String): Boolean {
        val trimmed = stripBom(text).trimStart()
        if (trimmed.isEmpty() || trimmed.first() == '{' || trimmed.first() == '[') return false
        val rows = parseRows(trimmed, detectDelimiter(trimmed))
        val first = rows.firstOrNull() ?: return false
        // A header row counts; so does a positional first row with a question.
        return hasHeader(first) || (first.size >= 4 && first[0].isNotBlank())
    }

    /**
     * Comma, tab or semicolon? Counted on the first line outside quotes: a
     * separator inside a quoted field must stay content, whichever one is used.
     *
     * The separator with the most occurrences wins. Ties keep existing
     * comma/tab files unchanged: semicolon wins only when strictly greater
     * than both others; when tab and semicolon tie, tab wins if it is strictly
     * greater than comma; in every other tie (including all three equal) comma
     * wins.
     */
    private fun detectDelimiter(text: String): Char {
        val line = text.substringBefore('\n').substringBefore('\r')
        var commas = 0
        var tabs = 0
        var semicolons = 0
        var quoted = false
        var i = 0
        while (i < line.length) {
            when {
                line[i] == '"' -> {
                    if (quoted && i + 1 < line.length && line[i + 1] == '"') i++
                    else quoted = !quoted
                }
                !quoted && line[i] == ',' -> commas++
                !quoted && line[i] == '\t' -> tabs++
                !quoted && line[i] == ';' -> semicolons++
            }
            i++
        }
        return when {
            semicolons > commas && semicolons > tabs -> ';'
            tabs > commas -> '\t'
            else -> ','
        }
    }

    /** Splits into records and fields, honouring RFC-4180 quoting. */
    fun parseRows(text: String, delimiter: Char = ','): List<List<String>> {
        val records = ArrayList<List<String>>()
        var field = StringBuilder()
        var record = ArrayList<String>()
        var quoted = false
        var i = 0
        val input = stripBom(text)
        while (i < input.length) {
            val c = input[i]
            when {
                quoted -> when (c) {
                    '"' -> {
                        if (i + 1 < input.length && input[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            quoted = false
                        }
                    }
                    else -> field.append(c)
                }
                c == '"' && field.isEmpty() -> quoted = true
                c == delimiter -> {
                    record += field.toString().trim()
                    field.setLength(0)
                }
                c == '\r' || c == '\n' -> {
                    record += field.toString().trim()
                    field.setLength(0)
                    // Treat \r\n as one record separator.
                    if (c == '\r' && i + 1 < input.length && input[i + 1] == '\n') i++
                    if (record.any { it.isNotEmpty() }) records += record.toList()
                    record = ArrayList()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || record.isNotEmpty()) {
            record += field.toString().trim()
            if (record.any { it.isNotEmpty() }) records += record.toList()
        }
        return records
    }

    /**
     * Parses [text] into the same DTO the JSON importer reads, so the existing
     * preview, dedup and importer paths are reused unchanged.
     *
     * [paperTitle] overrides the generated title (a picked file's name).
     */
    fun parse(
        text: String,
        paperTitle: String? = null,
        categoryTitle: String? = null,
        rowWarning: (Int) -> String = { "Invalid answer in row $it." },
        /**
         * A row with no question is dropped too, but for a different reason than
         * a bad answer — the warning must not blame the answer column. Tagged
         * here so `ImportViewModel`'s DROPPED count includes it even when a
         * caller does not supply its own formatter.
         */
        blankRowWarning: (Int) -> String = {
            droppedParserMessage("Row $it has no question and was skipped.")
        }
    ): Result {
        val delimiter = detectDelimiter(text)
        val rows = parseRows(text, delimiter)
        if (rows.isEmpty()) return Result(emptyFile(), emptyList(), 0)
        val headerCells = rows.first()

        val hasHeader = hasHeader(headerCells)
        val columns = if (hasHeader) headerCells.map { normalizeHeader(it) } else DEFAULT_COLUMNS
        fun cell(row: List<String>, name: String): String {
            val index = columns.indexOf(name)
            if (index < 0) return ""
            return row.getOrNull(index).orEmpty()
        }

        val paperId = "${LegacyParser.EPHEMERAL_PAPER_ID_PREFIX}csv-" +
            System.currentTimeMillis().toString(36)
        val categoryId = "$paperId-cat"
        val questions = ArrayList<QuestionDto>()
        val warnings = ArrayList<String>()
        var skipped = 0
        val dataRows = if (hasHeader) rows.drop(1) else rows
        dataRows.forEachIndexed { index, row ->
            val rowNumber = index + if (hasHeader) 2 else 1
            val questionText = cell(row, "question")
            if (questionText.isBlank()) {
                // Under-reported before: `skipped` grew but no warning was
                // emitted, so the completion report's rows-skipped count (which
                // counts DROPPED warnings) quietly left this row out.
                warnings += blankRowWarning(rowNumber)
                skipped++
                return@forEachIndexed
            }
            val answerRaw = cell(row, "answer").trim()
            // A file may carry an unsupported combined `options` column. The
            // parser has no shape for it, so a row that actually uses it must
            // be reported, not written as a blank flashcard.
            val combinedOptions = cell(row, "options").trim()
            val optionTexts = listOf("a", "b", "c", "d").map { cell(row, it) }
            // Keep each option's original a-d position. `mapIndexedNotNull`
            // compresses the indices when a blank option is dropped, while the
            // answer key is written against the original letters — so a blank
            // "a" would otherwise make "b" select "c", or reject "d" entirely.
            val optionsByPosition = optionTexts.mapIndexedNotNull { i, text ->
                if (text.isBlank()) null else i to OptionDto(
                    id = "csv-${index + 1}-${('a'.code + i).toChar()}",
                    text = text,
                    elements = listOf(ContentElement.TextElement(text))
                )
            }.toMap()
            val options = optionsByPosition.values.toList()
            if (options.isEmpty()) {
                // No option columns. Without an answer key this is a flashcard
                // (front/back) — valid. With a non-blank answer (or a populated
                // combined `options` column) there is nothing the answer can
                // name, and writing a blank card would silently discard it:
                // skip the row and say so instead.
                if (answerRaw.isNotEmpty() || combinedOptions.isNotEmpty()) {
                    warnings += rowWarning(rowNumber)
                    skipped++
                    return@forEachIndexed
                }
                val explanationText = cell(row, "explanation")
                questions += QuestionDto(
                    id = "csv-${index + 1}",
                    text = questionText,
                    elements = listOf(ContentElement.TextElement(questionText)),
                    explanation = explanationText,
                    explanationElements = listOf(ContentElement.TextElement(explanationText)),
                    tags = splitTags(cell(row, "tags"))
                )
                return@forEachIndexed
            }
            val answerIndex = when (answerRaw.lowercase()) {
                "a", "1" -> 0
                "b", "2" -> 1
                "c", "3" -> 2
                "d", "4" -> 3
                else -> optionTexts.indexOfFirst { it.isNotBlank() && it.equals(answerRaw, ignoreCase = true) }
            }
            // Resolve against the original position, never the compressed list:
            // the answer column uses a-d (or 1-4 / option text), not the index
            // of the option after blanks were removed.
            val answerOption = optionsByPosition[answerIndex]
            if (answerOption == null) {
                warnings += rowWarning(rowNumber)
                skipped++
                return@forEachIndexed
            }
            val explanationText = cell(row, "explanation")
            questions += QuestionDto(
                id = "csv-${index + 1}",
                text = questionText,
                elements = listOf(ContentElement.TextElement(questionText)),
                options = options,
                correctOptionIds = listOf(answerOption.id),
                explanation = explanationText,
                explanationElements = listOf(ContentElement.TextElement(explanationText)),
                tags = splitTags(cell(row, "tags"))
            )
        }
        val file = McqFileDto(
            papers = listOf(
                PaperDto(
                    id = paperId,
                    title = paperTitle?.takeIf { it.isNotBlank() } ?: FALLBACK_PAPER_TITLE,
                    categories = listOf(
                        CategoryDto(
                            id = categoryId,
                            title = categoryTitle?.takeIf { it.isNotBlank() }
                                ?: FALLBACK_CATEGORY_TITLE,
                            questions = questions
                        )
                    )
                )
            )
        )
        return Result(file, warnings, skipped)
    }

    private fun emptyFile() = McqFileDto()

    private fun stripBom(text: String): String =
        text.removePrefix("\uFEFF")

    private fun hasHeader(cells: List<String>): Boolean {
        val normalized = cells.map { normalizeHeader(it) }
        return "question" in normalized &&
            ("answer" in normalized || "options" in normalized || "explanation" in normalized)
    }

    /**
     * Headers are matched loosely: bank exporters spell the same column
     * `option a`, `option1`, `opt b`, `choice c` or `back`. Unmapped aliases do
     * not just lose the column — `hasHeader` accepts `option1..4`, so a row
     * whose answers named those options became a blank flashcard with no back
     * and the answer was discarded.
     */
    private fun normalizeHeader(raw: String): String = raw.trim().lowercase()
        .replace(Regex("[\\s_]+"), " ")
        .let { normalized ->
            when {
                normalized == "question" || normalized == "questions" -> "question"
                normalized == "answer" || normalized == "correct" || normalized == "correct answer" -> "answer"
                normalized.startsWith("explain") || normalized == "back" -> "explanation"
                normalized == "tags" || normalized == "tag" -> "tags"
                normalized == "a" || normalized == "b" ||
                    normalized == "c" || normalized == "d" -> normalized
                else -> OPTION_HEADER.matchEntire(normalized)?.groupValues?.get(1)?.let { letter ->
                    when (letter) {
                        "1" -> "a"
                        "2" -> "b"
                        "3" -> "c"
                        "4" -> "d"
                        else -> letter
                    }
                } ?: normalized
            }
        }

    /** `option a` / `option1` / `opt b` / `choice c` (and the 1-4 numbers). */
    private val OPTION_HEADER = Regex("""^(?:option|opt|choice)\s*([1-4a-d])$""")

    private fun splitTags(raw: String): List<String> = raw
        .split(';', '|')
        .flatMap { it.split(',') }
        .map { it.trim() }
        .filter { it.isNotEmpty() }
}
