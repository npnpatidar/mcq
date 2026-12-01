package com.mcqapp

import com.mcqapp.data.io.LegacyParser
import com.mcqapp.data.io.toOptionEntities
import com.mcqapp.data.io.toQuestionEntity
import com.mcqapp.domain.ContentElement
import com.mcqapp.util.CellSegment
import com.mcqapp.util.InlineHtml
import com.mcqapp.util.MAX_CELL_CHEM_FIELD_CHARS
import com.mcqapp.util.cellSegments
import com.mcqapp.util.chemCellHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class LegacyParserTest {

    /**
     * A deeply nested value under a key the walker does not read is skipped.
     * The skip used to recurse one frame per level, so a *valid* file that
     * was merely deep crashed the whole-file import with an uncaught
     * StackOverflowError — the slice reader's own depth budget never came
     * into play, because the value is never read. `skipValue` in
     * [com.mcqapp.data.io.JsonPull] now walks the containers iteratively.
     */
    @Test
    fun deeplyNestedSkippedValuesDoNotOverflowTheStack() {
        // A root key nothing reads, holding 50_000 nested arrays: well past
        // any stack, trivially legal JSON.
        val depth = 50_000
        val json = "{\"version\":1,\"papers\":[],\"junk\":" +
            "[".repeat(depth) + "]".repeat(depth) + "}"
        val file = LegacyParser.parse(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        assertEquals(0, file.papers.size)
    }

    /**
     * A foreign file can repeat an option id. Up to now the second `a`
     * REPLACE'd the first in the (questionId, optionId)-keyed store: one
     * option silently gone and the answer key pointing at the survivor.
     * Duplicate ids are now suffixed at the DTO boundary the way question
     * ids are — the first occurrence keeps its id (so `correctOptionIds`
     * still names the option it named), the text of every option is kept
     * verbatim, and each rename lands in the import warnings.
     */
    @Test
    fun duplicateOptionIdsKeepBothOptionsAndWarn() {
        val json = """
        {
          "version": 1,
          "papers": [{
            "id": "p1",
            "title": "P",
            "categories": [{
              "id": "c1",
              "title": "C",
              "questions": [{
                "id": "q1",
                "text": "Pick",
                "options": [
                  {"id": "a", "text": "X"},
                  {"id": "a", "text": "Y"}
                ],
                "correctOptionIds": ["a"]
              }]
            }]
          }]
        }
        """.trimIndent()
        val file = LegacyParser.parse(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        val options = file.papers.single().categories.single().questions.single().options

        assertEquals(listOf("a", "a-2"), options.map { it.id })
        assertEquals(listOf("X", "Y"), options.map { it.text })
        // The answer key still resolves to the option it named: the first one.
        assertEquals(listOf("a"), file.papers.single().categories.single().questions.single().correctOptionIds)
        assertTrue(
            "the rename must be warned",
            file.warnings.any { it.startsWith("Duplicate option id 'a' renamed to 'a-2'") }
        )
    }

    /**
     * Suffixing is also what makes re-import idempotent again: with unique
     * ids the stored option rows match the file one-for-one, so
     * [com.mcqapp.data.io.ContentHash.sameQuestionContent] sees a genuine
     * duplicate instead of a phantom every-import rewrite. (Before the fix
     * the store held one collapsed row against the file's two, and the
     * count check read the *lie* as a change.)
     */
    @Test
    fun aQuestionWithSuffixedOptionIdsReimportsAsADuplicate() {
        val json = """
        {
          "version": 1,
          "papers": [{
            "id": "p1",
            "title": "P",
            "categories": [{
              "id": "c1",
              "title": "C",
              "questions": [{
                "id": "q1",
                "text": "Pick",
                "options": [
                  {"id": "a", "text": "X"},
                  {"id": "a", "text": "Y"}
                ],
                "correctOptionIds": ["a"]
              }]
            }]
          }]
        }
        """.trimIndent()
        val dto = LegacyParser.parse(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
            .papers.single().categories.single().questions.single()
        val jsonSer = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val row = dto.toQuestionEntity(
            categoryId = "c1",
            sortOrder = 0,
            contentHash = "hash",
            json = jsonSer
        )
        // What the store holds after the import: keyed by (questionId, id),
        // REPLACE — with unique ids nothing collapses.
        val optionRows = dto.toOptionEntities(jsonSer)
            .groupBy { it.id }.values.map { it.last() }

        assertEquals(2, optionRows.size)
        assertTrue(
            "the very same file must read as a duplicate, not as an edit",
            com.mcqapp.data.io.ContentHash.sameQuestionContent(row, optionRows, dto)
        )
    }

    @Test
    fun parsesCanonicalSchema() {
        val json = """
        {
          "version": 1,
          "papers": [{
            "id": "p1",
            "title": "Paper",
            "categories": [{
              "id": "c1",
              "title": "Cat",
              "questions": [{
                "id": "q1",
                "text": "Question?",
                "options": [
                  {"id": "a", "text": "A"},
                  {"id": "b", "text": "B"}
                ],
                "correctOptionIds": ["b"],
                "explanation": "Because"
              }]
            }]
          }]
        }
        """.trimIndent()

        val file = LegacyParser.parse(json)
        assertEquals(1, file.papers.size)
        val paper = file.papers[0]
        assertEquals("p1", paper.id)
        assertEquals(1, paper.categories.size)
        val question = paper.categories[0].questions[0]
        assertEquals("q1", question.id)
        assertEquals(listOf("b"), question.correctOptionIds)
        assertEquals("Because", question.explanation)
    }

    @Test
    fun parsesMarksWithAliasesAndFallbacks() {        val json = """
        {
          "papers": [{
            "id": "p1",
            "title": "Paper",
            "categories": [{
              "id": "c1",
              "title": "Cat",
              "questions": [
                {"id": "q1", "text": "A?", "options": ["X", "Y"], "marks": 3},
                {"id": "q2", "text": "B?", "options": ["X", "Y"], "points": 2.5},
                {"id": "q3", "text": "C?", "options": ["X", "Y"], "weight": 0},
                {"id": "q4", "text": "D?", "options": ["X", "Y"]},
                {"id": "q5", "text": "E?", "options": ["X", "Y"], "marks": -2},
                {"id": "q6", "text": "F?", "options": ["X", "Y"], "marks": "lots"}
              ]
            }]
          }]
        }
        """.trimIndent()

        val questions = LegacyParser.parse(json).papers.single()
            .categories.single().questions
        assertEquals(3.0, questions[0].marks, 0.0001)
        assertEquals(2.5, questions[1].marks, 0.0001)
        assertEquals(0.0, questions[2].marks, 0.0001)
        assertEquals(1.0, questions[3].marks, 0.0001)
        assertEquals(1.0, questions[4].marks, 0.0001)
        assertEquals(1.0, questions[5].marks, 0.0001)
    }

    @Test
    fun parsesLegacyStringOptionsWithAnswerField() {
        val json = """
        {
          "papers": [{
            "title": "Legacy",
            "questions": [{
              "question": "Pick one",
              "options": ["Alpha", "Beta", "Gamma"],
              "answer": "Beta"
            }]
          }]
        }
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions[0]
        assertEquals("Pick one", question.text)
        assertEquals(3, question.options.size)
        assertEquals(listOf("b"), question.correctOptionIds)
    }

    @Test
    fun parsesLegacyCorrectIndex() {
        val json = """
        {
          "papers": [{
            "title": "Legacy",
            "questions": [{
              "text": "Pick one",
              "options": ["Alpha", "Beta"],
              "correctIndex": 1
            }]
          }]
        }
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions[0]
        assertEquals(listOf("b"), question.correctOptionIds)
    }

    /**
     * A `tags` array kept its entries verbatim while the `tags` string branch
     * trimmed, so an entry written as "Biology " was stored with its trailing
     * space: it folds to "biology " yet indexes as "biology", and the CSV, the
     * folded twin and the index disagreed about one tag. Both spellings now
     * trim and drop blanks, which is what every other reader assumes.
     */
    @Test
    fun parsesTagArrayEntriesTrimmedAndBlankFree() {
        val json = """
        {
          "papers": [{
            "title": "Tags",
            "questions": [{
              "text": "Pick one",
              "options": ["Alpha", "Beta"],
              "answer": "Alpha",
              "tags": ["Biology ", "", "   ", "Botany"]
            }]
          }]
        }
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions[0]
        assertEquals(listOf("Biology", "Botany"), question.tags)
        // The same file as a CSV string must agree exactly.
        val csvJson = json.replace("[\"Biology \", \"\", \"   \", \"Botany\"]", "\"Biology , , ,Botany\"")
        assertEquals(
            listOf("Biology", "Botany"),
            LegacyParser.parse(csvJson).papers[0].categories[0].questions[0].tags
        )
    }

    @Test
    fun bareArrayParsesUseUniqueCategoryIdsPerPaper() {
        val json = """
        [
          {"question": "Q1", "options": ["A", "B"]},
          {"question": "Q2", "options": ["C", "D"]}
        ]
        """.trimIndent()

        val first = LegacyParser.parse(json)
        // Paper ids derive from wall-clock millis: wait for the clock to tick
        // so the two parses cannot share an id (same-ms parses would flake).
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() == start) Thread.sleep(1)
        val second = LegacyParser.parse(json)
        assertEquals(1, first.papers.size)
        assertEquals(1, second.papers.size)
        val firstCat = first.papers[0].categories[0].id
        val secondCat = second.papers[0].categories[0].id
        assertTrue(firstCat.isNotBlank())
        assertTrue(secondCat.isNotBlank())
        // Same paper id and category id on re-parse would REPLACE the category
        // row and cascade-delete the first import's questions.
        assertTrue(
            "category ids must differ across parses (got $firstCat twice)",
            firstCat != secondCat
        )
        assertTrue(
            "category id must belong to its paper",
            firstCat.startsWith(first.papers[0].id)
        )
    }

    @Test
    fun bareArrayQuestionIdsAreStableAcrossParses() {
        val json = """
        [
          {"question": "Q1", "options": ["A", "B"]},
          {"question": "Q2", "options": ["C", "D"]}
        ]
        """.trimIndent()

        val first = LegacyParser.parse(json).papers[0].categories[0].questions.map { it.id }
        val second = LegacyParser.parse(json).papers[0].categories[0].questions.map { it.id }
        assertEquals(first, second)
        assertEquals(2, first.toSet().size)
    }

    @Test
    fun duplicateQuestionsGetUniqueIds() {
        val json = """
        [
          {"question": "Same", "options": ["A", "B"]},
          {"question": "Same", "options": ["A", "B"]}
        ]
        """.trimIndent()

        val ids = LegacyParser.parse(json).papers[0].categories[0].questions.map { it.id }
        assertEquals(2, ids.toSet().size)
    }

    @Test
    fun generatesIdsWhenMissing() {
        val json = """
        {
          "papers": [{
            "title": "No IDs",
            "questions": [{
              "text": "Q",
              "options": ["A", "B"],
              "correct": "A"
            }]
          }]
        }
        """.trimIndent()

        val file = LegacyParser.parse(json)
        assertTrue(file.papers[0].id.isNotBlank())
        assertTrue(file.papers[0].categories[0].id.isNotBlank())
        assertTrue(file.papers[0].categories[0].questions[0].id.isNotBlank())
        assertEquals(listOf("a"), file.papers[0].categories[0].questions[0].correctOptionIds)
    }

    @Test
    fun samplePaperAssetIsComprehensive() {
        val asset = java.io.File("src/main/assets/sample_paper.json")
        assertTrue("asset missing: ${asset.absolutePath}", asset.isFile)
        val file = LegacyParser.parse(asset.readText())
        // The shipped demo must import without a single complaint.
        assertEquals("sample asset produced warnings: ${file.warnings}", emptyList<String>(), file.warnings)
        val paper = file.papers.single()
        val questions = paper.categories.flatMap { it.questions }
        assertTrue("expected >= 20 questions, got ${questions.size}", questions.size >= 20)
        // top-level questions land in their own category instead of being dropped
        val root = paper.categories.filter { it.title == "Uncategorized" }
        assertEquals("expected exactly one Uncategorized root category", 1, root.size)
        assertTrue("expected the top-level question to land in Uncategorized",
            root[0].questions.any { it.id == "q-top-1" })
        assertTrue("nested categories expected",
            paper.categories.any { it.parentId == "cat-science" })

        var questionImages = 0
        var optionImages = 0
        var explanationImages = 0
        var mathElements = 0
        var questionTables = 0
        var optionTables = 0
        var explanationTables = 0
        var scalarQuestionImages = 0
        var scalarOptionImages = 0
        var scalarExplanationImages = 0
        var missingExplanation = 0
        var multiCorrect = 0
        var hindi = 0
        val unknownMathTags = sortedSetOf<String>()
        for (q in questions) {
            assertTrue("blank id", q.id.isNotBlank())
            assertTrue("blank text: ${q.id}", q.text.isNotBlank())
            assertTrue("unexpected option count: ${q.id}",
                q.options.isEmpty() || q.options.size >= 2 || q.id == "q-e5")
            val optionIds = q.options.map { it.id }.toSet()
            assertTrue("unresolved correct ids: ${q.id}",
                q.correctOptionIds.all { it in optionIds })
            if (q.correctOptionIds.size > 1) multiCorrect++
            if (DEVANAGARI.containsMatchIn(q.text)) hindi++
            if (q.explanation.isBlank()) missingExplanation++

            for (element in q.elements + q.explanationElements) {
                if (element is ContentElement.MathElement) {
                    unknownMathTags += MATHML_TAG.findAll(element.mathml)
                        .map { it.groupValues[1] }
                        .filterNot { it in MATHML_TAGS }
                }
            }
            questionImages += q.elements.count { it is ContentElement.ImageElement }
            explanationImages += q.explanationElements.count { it is ContentElement.ImageElement }
            mathElements += (q.elements + q.explanationElements).count { it is ContentElement.MathElement }
            questionTables += q.elements.count { it is ContentElement.TableElement }
            explanationTables += q.explanationElements.count { it is ContentElement.TableElement }
            for (option in q.options) {
                optionImages += option.elements.count { it is ContentElement.ImageElement }
                optionTables += option.elements.count { it is ContentElement.TableElement }
            }
            // The legacy scalar shapes are still accepted and still demonstrated.
            if (isPngDataUri(q.image)) scalarQuestionImages++
            if (isPngDataUri(q.explanationImage)) scalarExplanationImages++
            scalarOptionImages += q.options.count { isPngDataUri(it.image) }
        }

        // Rich content: pictures, formulas and tables in all three positions.
        assertTrue("expected pictures in questions, got $questionImages", questionImages >= 3)
        assertTrue("expected pictures in options, got $optionImages", optionImages >= 4)
        assertTrue("expected pictures in explanations, got $explanationImages", explanationImages >= 2)
        assertTrue("expected MathML formulas, got $mathElements", mathElements >= 8)
        assertTrue(
            "the sample bank's MathML uses tags MathJax does not accept: " +
                "$unknownMathTags — it renders as a bare \"Math input error\"",
            unknownMathTags.isEmpty()
        )
        assertTrue("expected tables in questions, got $questionTables", questionTables >= 2)
        assertTrue("expected tables in options, got $optionTables", optionTables >= 1)
        assertTrue("expected tables in explanations, got $explanationTables", explanationTables >= 2)
        // Legacy scalar picture fields remain in the demo.
        assertTrue("expected a scalar question image", scalarQuestionImages >= 1)
        assertTrue("expected a scalar option image", scalarOptionImages >= 1)
        assertTrue("expected a scalar explanation image", scalarExplanationImages >= 1)

        assertTrue("expected questions with several correct options, got $multiCorrect",
            multiCorrect >= 6)
        assertTrue("expected Hindi questions, got $hindi", hindi >= 5)
        assertTrue("expected edge questions without explanation, got $missingExplanation",
            missingExplanation >= 2)
        // Keyless is meaningful only where it is deliberate: the seven cards
        // have no key because their back is the explanation, and q-e1 is the
        // one ungraded-MCQ edge. Anything else keyless would be a broken
        // question.
        val keyless = questions.filter { it.correctOptionIds.isEmpty() }
        assertEquals(
            "expected exactly the seven cards plus q-e1 keyless, got ${keyless.map { it.id }}",
            8,
            keyless.size
        )
        assertEquals(
            "the keyless cards must be the seven demo flashcards",
            listOf(
                "q-e2", "q-fc-hi", "q-fc-image", "q-fc-image-back",
                "q-fc-math", "q-fc-passage", "q-fc-table"
            ),
            keyless.filter { it.options.isEmpty() }.map { it.id }.sorted()
        )
        assertTrue(
            "a keyless multiple-choice question must be the q-e1 edge only: " +
                keyless.filter { it.options.isNotEmpty() && it.id != "q-e1" }.map { it.id },
            keyless.all { it.options.isEmpty() || it.id == "q-e1" }
        )

        // Distinct text keeps the .apkg round trip able to tell questions apart.
        assertEquals("duplicate question text in the sample bank",
            questions.size, questions.map { it.text }.toSet().size)

        // Varied weights for shuffle/marks verification.
        val marks = paper.categories.single { it.title == "Order Check and Marks" }
            .questions.associate { it.id to it.marks }
        assertEquals(2.0, marks["q-o1"]!!, 0.0001)
        assertEquals(1.0, marks["q-o2"]!!, 0.0001)
        assertEquals(3.0, marks["q-o3"]!!, 0.0001)

        // The three question-level shapes the coverage audit added.
        val threeOptions = questions.single { it.id == "q-e6" }
        assertEquals("q-e6 demonstrates three options", 3, threeOptions.options.size)
        assertEquals("q-e6 demonstrates fractional marks", 0.5, threeOptions.marks, 0.0)
        // The demo must author real entities: replacing them with raw "<"/">"
        // would lose the shape under test even though it renders the same.
        assertTrue(
            "q-e6 must author its option as an HTML entity, not a raw <",
            threeOptions.options.any { it.text.contains("&lt;") }
        )
        assertTrue(
            "q-e6 must author its explanation with HTML entities",
            threeOptions.explanation.contains("&lt;") &&
                threeOptions.explanation.contains("&gt;")
        )
        // The entity must survive parsing and *render* as the comparison
        // sign: a raw "<" standing in for the authored entity would pass a
        // substring check while losing the thing the demo is for.
        val renderedOptions = threeOptions.options.map { InlineHtml.parse(it.text).text }
        assertTrue(
            "q-e6's less-than option must render as 5 < 6, got $renderedOptions",
            renderedOptions.any { it.trim() == "5 < 6" }
        )
        assertTrue(
            "q-e6's greater-than option must render as 5 > 6, got $renderedOptions",
            renderedOptions.any { it.trim() == "5 > 6" }
        )
        assertTrue(
            "an option still shows a raw entity: $renderedOptions",
            renderedOptions.none { it.contains("&lt;") || it.contains("&gt;") }
        )
        val renderedExplanation = InlineHtml.parse(threeOptions.explanation).text
        assertTrue(
            "q-e6's explanation must render the comparison signs, got '$renderedExplanation'",
            renderedExplanation.contains("5 < 6") &&
                renderedExplanation.contains("< and >")
        )
        assertTrue(
            "the explanation still shows a raw entity: '$renderedExplanation'",
            !renderedExplanation.contains("&lt;") && !renderedExplanation.contains("&gt;")
        )
        assertTrue("q-e6 demonstrates a long tag list", threeOptions.tags.size >= 6)

        val zeroMarks = questions.single { it.id == "q-o5" }
        assertEquals("q-o5 is worth zero marks on purpose", 0.0, zeroMarks.marks, 0.0)

        val stemAndOptions = questions.single { it.id == "q-vis-4" }
        assertTrue("q-vis-4 must carry a stem picture",
            stemAndOptions.elements.any { it is ContentElement.ImageElement })
        assertTrue("every q-vis-4 option must carry a picture and its name label",
            stemAndOptions.options.all { option ->
                option.elements.any { it is ContentElement.ImageElement } && option.text.isNotBlank()
            })
        val correctOption = stemAndOptions.options.filter { it.id in stemAndOptions.correctOptionIds }
        assertEquals("q-vis-4 must key exactly one option", 1, correctOption.size)
        assertEquals("the correct q-vis-4 option must be named",
            "Square", correctOption.single().text.trim())

        // Reading passages: two groups, every member resolves, one standalone
        // question shares the category without joining a passage, and the
        // passage body carries rich content (a table) like a question can.
        assertEquals(
            "expected the two demo passages",
            listOf("passage-1", "passage-2"),
            file.passages.map { it.id }
        )
        assertEquals("The Water Cycle", file.passages[0].title)
        assertEquals("खाद्य शृंखला", file.passages[1].title)
        assertTrue(
            "the demo passage should carry a table",
            file.passages[0].elements.any { it is ContentElement.TableElement }
        )
        val passageIds = file.passages.map { it.id }.toSet()
        val members = questions.filter { !it.passageId.isNullOrBlank() }
        assertEquals("expected six passage members", 6, members.size)
        assertTrue(
            "a member points at a passage that is not in the file",
            members.all { it.passageId in passageIds }
        )
        assertTrue(
            "the standalone passage-category question should have no passage",
            questions.single { it.id == "q-psg-6" }.passageId.isNullOrBlank()
        )
    }

    private val DEVANAGARI = Regex("[\\u0900-\\u097F]")

    private val MATHML_TAG = Regex("</?([a-zA-Z][a-zA-Z0-9]*)")

    /** The subset of MathML the bundled MathJax build accepts. */
    private val MATHML_TAGS = setOf(
        "math", "mrow", "mi", "mn", "mo", "mtext", "mspace", "ms", "mlabeledtr",
        "msub", "msup", "msubsup", "mfrac", "msqrt", "mroot", "mstyle", "mpadded",
        "mphantom", "menclose", "mfenced", "mtable", "mtr", "mtd", "munder",
        "mover", "munderover", "merror", "semantics", "annotation", "maction"
    )

    private fun isPngDataUri(src: String?): Boolean {
        if (src == null || !src.startsWith("data:image/png;base64,")) return false
        return try {
            val bytes = java.util.Base64.getMimeDecoder()
                .decode(src.substringAfter(","))
            bytes.size > 8 &&
                bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    @Test
    fun topLevelQuestionsCoexistWithCategories() {
        val json = """
        {
          "papers": [{
            "id": "p1",
            "title": "Paper",
            "categories": [{
              "id": "c1",
              "title": "Cat",
              "questions": [{"id": "q1", "text": "In cat?", "options": ["A", "B"]}]
            }],
            "questions": [{"id": "q2", "text": "Top level?", "options": ["A", "B"]}]
          }]
        }
        """.trimIndent()

        val paper = LegacyParser.parse(json).papers.single()
        assertEquals(2, paper.categories.size)
        val root = paper.categories.single { it.title == "Uncategorized" }
        assertEquals(listOf("q2"), root.questions.map { it.id })
        assertEquals(listOf("q1"), paper.categories.single { it.id == "c1" }.questions.map { it.id })
    }

    @Test
    fun parsesExplanationImageAliases() {
        val json = """
        {
          "papers": [{
            "title": "T",
            "questions": [
              {"text": "Q1", "options": ["A", "B"], "explanationImage": "data:image/png;base64,AAA"},
              {"text": "Q2", "options": ["A", "B"], "explanation_image": "https://example.com/e.png"},
              {"text": "Q3", "options": ["A", "B"]}
            ]
          }]
        }
        """.trimIndent()

        val questions = LegacyParser.parse(json).papers[0].categories[0].questions
        assertEquals("data:image/png;base64,AAA", questions[0].explanationImage)
        assertEquals("https://example.com/e.png", questions[1].explanationImage)
        assertEquals(null, questions[2].explanationImage)
    }

    @Test(expected = RuntimeException::class)
    fun malformedJsonThrows() {
        LegacyParser.parse("{not json at all")
    }

    @Test
    fun validJsonWithoutPapersParsesEmpty() {
        val file = LegacyParser.parse("""{"version": 1}""")
        assertTrue(file.papers.isEmpty())
        assertTrue(file.bookmarks.isEmpty())
        assertTrue(file.attempts.isEmpty())
        assertTrue(file.warnings.isEmpty())
    }

    @Test
    fun scalarRootReportsDiagnosticInsteadOfSilentEmpty() {
        val file = LegacyParser.parse("42")
        assertTrue(file.papers.isEmpty())
        assertEquals(1, file.warnings.size)
        assertTrue(file.warnings[0].contains("scalar"))
    }

    @Test
    fun malformedPaperIsSkippedWithRowDiagnostic() {
        val json = """
        {
          "papers": [
            {"id": "p1", "title": "Good", "categories": []},
            "not an object"
          ]
        }
        """.trimIndent()

        val file = LegacyParser.parse(json)
        assertEquals(1, file.papers.size)
        assertEquals("p1", file.papers[0].id)
        assertEquals(1, file.warnings.size)
        assertTrue(file.warnings[0].contains("paper 2"))
    }

    @Test
    fun malformedQuestionRowIsSkippedWithRowDiagnostic() {
        val json = """
        {
          "papers": [{
            "id": "p1",
            "title": "Paper",
            "categories": [{
              "id": "c1",
              "title": "Cat",
              "questions": [
                {"id": "q1", "text": "Fine?", "options": ["A", "B"], "correctOptionIds": ["a"]},
                42
              ]
            }]
          }]
        }
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val questions = file.papers[0].categories[0].questions
        assertEquals(1, questions.size)
        assertEquals("q1", questions[0].id)
        assertEquals(1, file.warnings.size)
        assertTrue(file.warnings[0].contains("question 2"))
    }

    @Test
    fun parsesStructuredElementsFormat() {
        val json = """
        [
          {
            "question_num": "1.)",
            "question_elements": [
              {"type": "text", "content": "Match the kings:"},
              {"type": "table", "content": [["King", "Year"], ["Akbar", "1556"]]}
            ],
            "options_elements": {
              "a": [{"type": "text", "content": "Jalal"}],
              "b": [{"type": "text", "content": "Mansingh"}]
            },
            "answer": "a",
            "explanation_elements": [
              {"type": "text", "content": "Jalal was sent in 1572."}
            ]
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions[0]
        // question_num is a bank serial, not content: it must not leak into
        // the elements or the text.
        assertEquals(
            listOf(
                com.mcqapp.domain.ContentElement.TextElement("Match the kings:"),
                com.mcqapp.domain.ContentElement.TableElement(
                    listOf(listOf("King", "Year"), listOf("Akbar", "1556"))
                )
            ),
            question.elements
        )
        assertEquals("Match the kings:", question.text)
        assertEquals(
            listOf("a"),
            question.correctOptionIds
        )
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.TextElement("Jalal")),
            question.options[0].elements
        )
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.TextElement("Jalal was sent in 1572.")),
            question.explanationElements
        )
    }

    /**
     * An AI bank may put a chem element object in a table cell while the
     * chemistry block is on. Storage is one string per cell, so the importer
     * rebuilds the canonical marker from those fields — including escaping and
     * the readable handles body — and ignores the export-only diagram.
     */
    @Test
    fun chemObjectTableCellNormalisesToTheCanonicalMarker() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "table", "content": [
                ["Structure", "Name"],
                [{"type": "chem", "content": {
                    "smiles": "CCO",
                    "formula": "C2H6O",
                    "caption": "ethanol",
                    "spoken": "a two carbon chain with one hydroxyl group"
                }}, "Ethanol"]
              ]}
            ],
            "options_elements": {
              "a": [{"type": "text", "content": "Yes"}],
              "b": [{"type": "text", "content": "No"}]
            },
            "answer": "a"
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        assertEquals(emptyList<String>(), file.warnings)
        val question = file.papers[0].categories[0].questions.single()
        val table = question.elements.filterIsInstance<ContentElement.TableElement>().single()
        assertEquals("Ethanol", table.rows[1][1])
        assertEquals(
            com.mcqapp.util.chemCellHtml(
                ContentElement.ChemElement(
                    smiles = "CCO",
                    formula = "C2H6O",
                    caption = "ethanol",
                    spoken = "a two carbon chain with one hydroxyl group",
                    diagram = ""
                )
            ),
            table.rows[1][0]
        )
    }

    /**
     * A cell object the schema does not allow is rejected per cell, with a
     * warning: the question and its other cells must survive. Before this,
     * a non-string cell threw out of the whole import.
     */
    @Test
    fun malformedTableCellObjectDropsOnlyThatCell() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "table", "content": [
                ["Kept", "Dropped", "Also kept"],
                ["one", {"type": "image", "content": "pic.png"}, "two"],
                [{"type": "chem", "content": {"formula": "H2O"}}, "three", "four"]
              ]}
            ],
            "options_elements": {
              "a": [{"type": "text", "content": "Yes"}],
              "b": [{"type": "text", "content": "No"}]
            },
            "answer": "a"
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions.single()
        val table = question.elements.filterIsInstance<ContentElement.TableElement>().single()
        assertEquals(listOf("one", "", "two"), table.rows[1])
        assertEquals(listOf("", "three", "four"), table.rows[2])
        val cellWarnings = file.warnings.filter { it.contains("table cell") }
        assertEquals("each malformed cell is reported, the question is kept", 2, cellWarnings.size)
        assertTrue(
            "the picture cell must name row 2, column 2: $cellWarnings",
            cellWarnings.any { it.contains("table cell r2c2") }
        )
        assertTrue(
            "the no-SMILES cell must name row 3, column 1: $cellWarnings",
            cellWarnings.any { it.contains("table cell r3c1") }
        )
    }

    @Test
    fun imageElementContentExtractsTheImgSrc() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "text", "content": "Identify the shape:"}
            ],
            "options_elements": {
              "a": [{"type": "image", "content": "<br/><img src=\"/tmp/q100/img/fig20.png\" />"}]
            },
            "answer": "a"
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions[0]
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.ImageElement("/tmp/q100/img/fig20.png")),
            question.options[0].elements
        )
    }

    /** Chemistry is the one block whose content is an object, read in all three positions. */
    @Test
    fun chemElementReadsAllFiveFieldsInEveryPosition() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "text", "content": "Draw:"},
              {"type": "chem", "content": {
                "smiles": "c1ccccc1", "formula": "C6H6", "caption": "benzene",
                "spoken": "benzene ring", "diagram": "data:image/png;base64,AAA"
              }}
            ],
            "options_elements": {
              "a": [{"type": "chem", "content": {"smiles": "CCO", "caption": "ethanol"}}],
              "b": [{"type": "text", "content": "water"}]
            },
            "answer": "a",
            "explanation_elements": [
              {"type": "chem", "content": {"smiles": "CCO", "formula": "C2H6O"}}
            ]
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val q = file.papers[0].categories[0].questions[0]
        assertEquals(emptyList<String>(), file.warnings)
        assertEquals(
            listOf(
                com.mcqapp.domain.ContentElement.TextElement("Draw:"),
                com.mcqapp.domain.ContentElement.ChemElement(
                    smiles = "c1ccccc1", formula = "C6H6", caption = "benzene",
                    spoken = "benzene ring", diagram = "data:image/png;base64,AAA"
                )
            ),
            q.elements
        )
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.ChemElement("CCO", caption = "ethanol")),
            q.options.single { it.id == "a" }.elements
        )
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.ChemElement("CCO", formula = "C2H6O")),
            q.explanationElements
        )
    }

    /** SMILES is required: a chem block with none is dropped, not guessed. */
    @Test
    fun chemElementWithoutSmilesIsDroppedWithAWarning() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "text", "content": "Draw:"},
              {"type": "chem", "content": {"formula": "C6H6", "caption": "benzene"}},
              {"type": "chem", "content": "c1ccccc1"}
            ],
            "options": ["A"],
            "answer": "a"
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val q = file.papers[0].categories[0].questions[0]
        assertEquals(listOf(com.mcqapp.domain.ContentElement.TextElement("Draw:")), q.elements)
        assertEquals(2, file.warnings.count { it.contains("chem element") })
    }

    /** Existing prose that happens to be a SMILES string is never reinterpreted. */
    @Test
    fun plainTextSmilesStaysPlainText() {
        val json = """[{"text":"c1ccccc1","options":["A"],"answer":"a"}]"""
        val q = LegacyParser.parse(json).papers[0].categories[0].questions[0]
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.TextElement("c1ccccc1")),
            q.elements
        )
        assertTrue(q.elements.none { it is com.mcqapp.domain.ContentElement.ChemElement })
    }

    @Test
    fun oldStringFormatStillParsesWithElementsPopulated() {
        val json = """
        [
          {"text": "Plain question?", "options": ["A", "B"], "answer": "a"}
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions[0]
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.TextElement("Plain question?")),
            question.elements
        )
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.TextElement("A")),
            question.options[0].elements
        )
    }

    @Test
    fun cleanFileProducesNoDiagnostics() {
        val json = """
        {
          "papers": [{
            "id": "p1",
            "title": "Paper",
            "categories": [{
              "id": "c1",
              "title": "Cat",
              "questions": [
                {"id": "q1", "text": "Fine?", "options": ["A", "B"], "correctOptionIds": ["a"]}
              ]
            }]
          }]
        }
        """.trimIndent()

        val file = LegacyParser.parse(json)
        assertTrue(file.warnings.isEmpty())
    }

    @Test
    fun questionNumIsIgnoredWithPlainText() {
        val json = """
        [
          {"question_num": "10.)", "text": "What is 2+2?", "options": ["3", "4"], "answer": "b"}
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions[0]
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.TextElement("What is 2+2?")),
            question.elements
        )
        assertEquals("What is 2+2?", question.text)
    }

    @Test
    fun embeddedMathBlocksBecomeMathElements() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "text", "content": "Solve <math><mi>x</mi></math> then <MATH><mn>2</mn></MATH> done"}
            ],
            "options": ["A"],
            "answer": "a"
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions[0]
        assertEquals(
            listOf(
                com.mcqapp.domain.ContentElement.TextElement("Solve "),
                com.mcqapp.domain.ContentElement.MathElement("<math><mi>x</mi></math>"),
                com.mcqapp.domain.ContentElement.TextElement(" then "),
                com.mcqapp.domain.ContentElement.MathElement("<MATH><mn>2</mn></MATH>"),
                com.mcqapp.domain.ContentElement.TextElement(" done")
            ),
            question.elements
        )
        assertEquals("Solve  then  done", question.text)
    }

    /**
     * A text block may carry an inline `<img>` between prose runs. The parser
     * splits on it with extractImgSrc, so the picture renders instead of the
     * tag showing as literal text (owner: "no schema for inline image").
     */
    @Test
    fun inlineImgInTextSplitsIntoTextImageText() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "text", "content": "Before <img src=\"data:image/png;base64,AA\"> after"}
            ],
            "options": ["A"],
            "answer": "a"
          }
        ]
        """.trimIndent()

        val question = LegacyParser.parse(json).papers[0].categories[0].questions[0]
        assertEquals(
            listOf(
                com.mcqapp.domain.ContentElement.TextElement("Before "),
                com.mcqapp.domain.ContentElement.ImageElement("data:image/png;base64,AA"),
                com.mcqapp.domain.ContentElement.TextElement(" after")
            ),
            question.elements
        )
        assertEquals("Before  after", question.text)
    }

    /** A malformed `<img>` with no src is content, not a broken picture. */
    @Test
    fun inlineImgWithoutSrcStaysPlainText() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "text", "content": "Look <img alt=\"broken\"> here"}
            ],
            "options": ["A"],
            "answer": "a"
          }
        ]
        """.trimIndent()

        val question = LegacyParser.parse(json).papers[0].categories[0].questions[0]
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.TextElement("Look <img alt=\"broken\"> here")),
            question.elements
        )
    }

    /** `data-src` is a different attribute: the tag stays literal text. */
    @Test
    fun inlineImgWithOnlyDataSrcStaysPlainText() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "text", "content": "Look <img data-src=\"https://example.com/x.png\"> here"}
            ],
            "options": ["A"],
            "answer": "a"
          }
        ]
        """.trimIndent()

        val question = LegacyParser.parse(json).papers[0].categories[0].questions[0]
        assertEquals(
            listOf(com.mcqapp.domain.ContentElement.TextElement("Look <img data-src=\"https://example.com/x.png\"> here")),
            question.elements
        )
    }

    /** With both attributes present, the plain `src` wins. */
    @Test
    fun inlineImgPrefersSrcOverDataSrc() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "text", "content": "See <img data-src=\"https://example.com/no.png\" src=\"data:image/png;base64,AA\"> now"}
            ],
            "options": ["A"],
            "answer": "a"
          }
        ]
        """.trimIndent()

        val question = LegacyParser.parse(json).papers[0].categories[0].questions[0]
        assertEquals(
            listOf(
                com.mcqapp.domain.ContentElement.TextElement("See "),
                com.mcqapp.domain.ContentElement.ImageElement("data:image/png;base64,AA"),
                com.mcqapp.domain.ContentElement.TextElement(" now")
            ),
            question.elements
        )
    }

    /** Math and image splitting share one ordered pass over the text run. */
    @Test
    fun mathAndInlineImgInOneTextRunSplitInOrder() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "text", "content": "A <math><mi>x</mi></math> B <img src=\"https://example.com/f.png\"> C <math><mi>y</mi></math> D"}
            ],
            "options": ["A"],
            "answer": "a"
          }
        ]
        """.trimIndent()

        val question = LegacyParser.parse(json).papers[0].categories[0].questions[0]
        assertEquals(
            listOf(
                com.mcqapp.domain.ContentElement.TextElement("A "),
                com.mcqapp.domain.ContentElement.MathElement("<math><mi>x</mi></math>"),
                com.mcqapp.domain.ContentElement.TextElement(" B "),
                com.mcqapp.domain.ContentElement.ImageElement("https://example.com/f.png"),
                com.mcqapp.domain.ContentElement.TextElement(" C "),
                com.mcqapp.domain.ContentElement.MathElement("<math><mi>y</mi></math>"),
                com.mcqapp.domain.ContentElement.TextElement(" D")
            ),
            question.elements
        )
    }

    @Test
    fun unclosedMathStaysPlainText() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "text", "content": "Broken <math><mi>x</mi> formula"}
            ],
            "options": ["A"],
            "answer": "a"
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions[0]
        assertEquals(
            listOf(
                com.mcqapp.domain.ContentElement.TextElement("Broken <math><mi>x</mi> formula")
            ),
            question.elements
        )
    }

    @Test
    fun localImagePathsWarnOnceWithExample() {
        val json = """
        [
          {
            "id": "q1",
            "question_elements": [
              {"type": "text", "content": "See figure:"},
              {"type": "image", "content": "<img src=\"/tmp/q100/img/fig20.png\" />"}
            ],
            "options": ["A"],
            "answer": "a"
          },
          {
            "id": "q2",
            "question_elements": [
              {"type": "image", "content": "<img src=\"file:///sdcard/img/fig21.png\" />"}
            ],
            "options": ["A"],
            "answer": "a"
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val questions = file.papers[0].categories[0].questions
        // Parsing itself is exact: the srcs survive verbatim.
        assertEquals(
            com.mcqapp.domain.ContentElement.ImageElement("/tmp/q100/img/fig20.png"),
            questions[0].elements[1]
        )
        assertEquals(1, file.warnings.size)
        assertTrue(file.warnings[0].contains("2 image(s) in 2 question(s)"))
        assertTrue(file.warnings[0].contains("/tmp/q100/img/fig20.png"))
    }

    @Test
    fun portableImageSourcesWarnNothing() {
        val json = """
        [
          {
            "id": "q1",
            "question_elements": [
              {"type": "image", "content": "data:image/png;base64,iVBORw0KGgo="},
              {"type": "image", "content": "<img src=\"https://example.com/fig.png\" />"},
              {"type": "image", "content": "<img src=\"content://media/external/images/1\" />"}
            ],
            "options": ["A"],
            "answer": "a"
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions[0]
        assertEquals(3, question.elements.size)
        assertEquals(
            com.mcqapp.domain.ContentElement.ImageElement("content://media/external/images/1"),
            question.elements[2]
        )
        assertTrue(file.warnings.isEmpty())
    }

    // --- scheduling: the FSRS memory model travels beside the legacy columns ---

    private fun schedulingJson(scheduling: String) = """
        {
          "version": 1,
          "papers": [{
            "id": "p1",
            "title": "Paper",
            "categories": [{
              "id": "c1",
              "title": "Cat",
              "questions": [{
                "id": "q1",
                "text": "Question?",
                "options": [{"id": "a", "text": "A"}],
                "correctOptionIds": ["a"]
              }]
            }]
          }],
          "scheduling": $scheduling
        }
        """.trimIndent()

    @Test
    fun parsesTheFsrsMemoryModelOutOfSchedulingEntries() {
        val file = LegacyParser.parse(
            schedulingJson(
                """{"q1": {"ease": 2.5, "intervalDays": 3, "dueAt": 123,
                     "reps": 2, "lapses": 1, "leech": true, "lastReviewedAt": 99,
                     "difficulty": 5.4, "stability": 3.2,
                     "cardState": "REVIEW", "reviewCount": 7}}"""
            )
        )
        val schedule = file.scheduling["q1"]!!
        // The FSRS memory model survives the parse untouched — this is the
        // regression the dropped-fields fix guards.
        assertEquals(5.4, schedule.difficulty, 0.0001)
        assertEquals(3.2, schedule.stability, 0.0001)
        assertEquals("REVIEW", schedule.cardState)
        assertEquals(7, schedule.reviewCount)
        // And the legacy columns still travel with it.
        assertEquals(3, schedule.intervalDays)
        assertEquals(123L, schedule.dueAt)
        assertEquals(1, schedule.lapses)
        assertTrue(schedule.leech)
    }

    @Test
    fun aLegacySchedulingEntryDefaultsItsMemoryModel() {
        val file = LegacyParser.parse(
            schedulingJson(
                """{"q1": {"ease": 2.5, "intervalDays": 0, "dueAt": 0,
                     "reps": 0, "lapses": 0, "leech": false, "lastReviewedAt": 0}}"""
            )
        )
        val schedule = file.scheduling["q1"]!!
        // No FSRS fields in the file: the card imports at new rather than
        // pretending to know a stability it never carried.
        assertEquals(0.0, schedule.difficulty, 0.0001)
        assertEquals(0.0, schedule.stability, 0.0001)
        assertEquals("NEW", schedule.cardState)
        assertEquals(0, schedule.reviewCount)
    }

    @Test
    fun corruptSchedulingValuesFallBackToDefaultsInsteadOfThrowing() {
        // One unreadable entry costs that card's schedule, never the import:
        // wrong-typed numbers, an unknown state name, a non-object entry and
        // a non-object scheduling map are all tolerated.
        val file = LegacyParser.parse(
            schedulingJson(
                """{"q1": {"difficulty": "oops", "stability": true,
                     "cardState": "banana", "reviewCount": "many"},
                    "q2": 7},
                   "schedulingExtra": []"""
            )
        )
        val schedule = file.scheduling["q1"]!!
        assertEquals(0.0, schedule.difficulty, 0.0001)
        assertEquals(0.0, schedule.stability, 0.0001)
        assertEquals("NEW", schedule.cardState)
        assertEquals(0, schedule.reviewCount)
        // A non-object entry is skipped wholesale.
        assertEquals(null, file.scheduling["q2"])
    }

    @Test
    fun aNonObjectSchedulingMapYieldsNoSchedules() {
        val json = """
        {
          "version": 1,
          "papers": [],
          "scheduling": ["q1", "q2"]
        }
        """.trimIndent()
        val file = LegacyParser.parse(json)
        assertTrue(file.scheduling.isEmpty())
        assertTrue(file.warnings.isEmpty())
    }

    /**
     * The streaming parse must be indistinguishable from the whole-file one:
     * same papers in the same order, same tail fields, same warnings. Both
     * share one root walk, so this pins that they cannot drift apart.
     */
    @Test
    fun streamedPapersMatchTheWholeFileParse() {
        val json = """
        {
          "version": 3,
          "papers": [
            {"id":"p1","title":"First","categories":[
              {"id":"c1","title":"Cat","questions":[
                {"id":"q1","text":"One?","options":[{"id":"a","text":"A"}],"correctOptionIds":["a"]},
                {"id":"q2","text":"Two?","options":[{"id":"a","text":"A"}],"correctOptionIds":["a"]}]}]},
            {"id":"p2","title":"Second","categories":[
              {"id":"c2","title":"Cat","questions":[
                {"id":"q3","text":"Three?","options":[{"id":"a","text":"A"}],"correctOptionIds":["a"]}]}]}
          ],
          "bookmarks": ["q1"],
          "attempts": [],
          "warnings": [],
          "scheduling": {"q1": {"ease": 2.5}},
          "passages": [
            {"id":"ps1","title":"Read","elements":[{"type":"text","content":"Body"}]}
          ]
        }
        """.trimIndent()

        val whole = LegacyParser.parse(json)
        val streamed = mutableListOf<com.mcqapp.data.io.PaperDto>()
        val tail = LegacyParser.streamPapers(
            ByteArrayInputStream(json.toByteArray())
        ) { streamed += it }

        assertEquals(whole.papers, streamed)
        assertEquals(whole.version, tail.version)
        assertEquals(whole.bookmarks, tail.bookmarks)
        assertEquals(whole.attempts, tail.attempts)
        assertEquals(whole.scheduling, tail.scheduling)
        assertEquals(whole.passages, tail.passages)
        assertEquals(whole.warnings, tail.warnings)
    }

    /** Each paper is handed over as it is read, in file order. */
    @Test
    fun streamedPapersArriveInOrder() {
        val json = """
        {"version":1,"papers":[
          {"id":"p1","title":"A","categories":[]},
          {"id":"p2","title":"B","categories":[]},
          {"id":"p3","title":"C","categories":[]}]}
        """.trimIndent()
        val ids = mutableListOf<String>()
        LegacyParser.streamPapers(ByteArrayInputStream(json.toByteArray())) {
            ids += it.id
        }
        assertEquals(listOf("p1", "p2", "p3"), ids)
    }

    /** The DOCX wrapper shape (`questions`, no `papers`) streams one paper. */
    @Test
    fun streamsTheRootQuestionsWrapperAsOnePaper() {
        val json = """
        {"questions":[
          {"id":"q1","text":"One?","options":[{"id":"a","text":"A"}],"correctOptionIds":["a"]}]}
        """.trimIndent()
        val papers = mutableListOf<com.mcqapp.data.io.PaperDto>()
        LegacyParser.streamPapers(ByteArrayInputStream(json.toByteArray())) { papers += it }
        assertEquals(1, papers.size)
        assertEquals(1, papers[0].categories.flatMap { it.questions }.size)
    }

    /**
     * A JSON object's keys may come in any order. A root `questions` wrapper
     * placed *before* `papers` must not become an extra paper: the whole-file
     * walk decides after reading the whole object (papers present means the
     * wrapper's questions are dropped), while the streaming walk used by the
     * preview and by large imports decides the moment it reads the key. The
     * two readers must agree, or the preview's paper list differs from what
     * the import writes.
     */
    @Test
    fun rootQuestionsBeforePapersAddsNoPaper() {
        val json = """
        {"questions":[{"id":"rq","text":"Root?","options":[{"id":"a","text":"A"}],"correctOptionIds":["a"]}],
         "papers":[{"id":"p1","title":"Real","categories":[{"id":"c1","title":"Cat","questions":[
           {"id":"q1","text":"One?","options":[{"id":"a","text":"A"}],"correctOptionIds":["a"]}]}]}]}
        """.trimIndent()

        val whole = LegacyParser.parse(ByteArrayInputStream(json.toByteArray(Charsets.UTF_8))).papers
        val streamed = mutableListOf<String>()
        LegacyParser.streamImport(
            ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)),
            object : LegacyParser.ImportStreamSink {
                override fun onPaper(header: LegacyParser.PaperHeader) {
                    streamed += header.id
                }

                override fun onCategory(category: com.mcqapp.data.io.CategoryDto) = Unit

                override fun onQuestions(
                    categoryId: String,
                    questions: List<com.mcqapp.data.io.QuestionDto>
                ) = Unit
            }
        )

        assertEquals(whole.map { it.id }, streamed)
    }

    /** A bare questions array streams the single ephemeral paper. */
    @Test
    fun streamsABareQuestionsArrayAsOnePaper() {
        val json = """
        [{"id":"q1","text":"One?","options":[{"id":"a","text":"A"}],"correctOptionIds":["a"]}]
        """.trimIndent()
        val papers = mutableListOf<com.mcqapp.data.io.PaperDto>()
        val tail = LegacyParser.streamPapers(ByteArrayInputStream(json.toByteArray())) { papers += it }
        assertEquals(1, papers.size)
        assertTrue(tail.passages.isEmpty())
    }

    private val rootCategoriesJson = """
        {
          "categories": [
            {"id":"c1","title":"One","questions":[
              {"id":"q1","text":"Q1?","options":[{"id":"a","text":"A"}],"correctOptionIds":["a"]}
            ]},
            {"id":"c2","title":"Two","questions":[
              {"id":"q2","text":"Q2?","options":[{"id":"a","text":"A"}],"correctOptionIds":["a"]}
            ]}
          ]
        }
    """.trimIndent()

    /** Root `categories` used to be skipped, importing as an empty bank. */
    @Test
    fun rootCategoriesBecomeAnEphemeralPaper() {
        val file = LegacyParser.parse(rootCategoriesJson)
        assertEquals("no warnings: ${file.warnings}", emptyList<String>(), file.warnings)
        assertEquals(1, file.papers.size)
        val paper = file.papers.single()
        assertTrue(paper.id.startsWith(LegacyParser.EPHEMERAL_PAPER_ID_PREFIX))
        assertEquals(listOf("c1", "c2"), paper.categories.map { it.id })
        assertEquals(
            listOf("q1", "q2"),
            paper.categories.flatMap { cat -> cat.questions.map { it.id } }
        )
    }

    /** Both whole-file entry points must see root categories identically. */
    @Test
    fun rootCategoriesMatchBetweenParseAndStreamPapers() {
        val whole = LegacyParser.parse(rootCategoriesJson)
        val streamed = mutableListOf<com.mcqapp.data.io.PaperDto>()
        LegacyParser.streamPapers(ByteArrayInputStream(rootCategoriesJson.toByteArray())) { streamed += it }
        assertEquals(1, whole.papers.size)
        assertEquals(1, streamed.size)
        assertEquals(whole.papers.single().categories.map { it.id }, streamed.single().categories.map { it.id })
        assertEquals(
            whole.papers.single().categories.flatMap { it.questions.map { q -> q.id } },
            streamed.single().categories.flatMap { it.questions.map { q -> q.id } }
        )
    }

    /**
     * A wrong-typed cell object is a bad cell, not a fatal parse error: the
     * question survives, the row keeps its width, and each unusable cell gets
     * one positional warning. A wrong-typed optional field is ignored and its
     * cell is kept. The safe casts are load-bearing — `jsonPrimitive` used to
     * throw and `safeQuestion` then dropped the whole question.
     */
    @Test
    fun wrongTypedTableCellFieldsNeverDropTheQuestion() {
        val huge = "C".repeat(MAX_CELL_CHEM_FIELD_CHARS * 2)
        val json = """
        [
          {
            "question_elements": [
              {"type": "table", "content": [
                ["A", "B", "C"],
                ["keep", {"type": ["chem"], "content": {"smiles": "C"}}, "keep2"],
                [{"type": "chem", "content": {"smiles": {"nested": true}}},
                 {"type": {"kind": "chem"}, "content": {"smiles": "C"}}, "y"],
                [{"type": "chem", "content": {"smiles": "C", "formula": {"huge": "$huge"}}}, "z", "w"]
              ]}
            ],
            "options_elements": {
              "a": [{"type": "text", "content": "Yes"}],
              "b": [{"type": "text", "content": "No"}]
            },
            "answer": "a"
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions.single()
        val table = question.elements.filterIsInstance<ContentElement.TableElement>().single()
        assertEquals("the question must survive", 1,
            file.papers[0].categories[0].questions.size)
        assertTrue("every row must keep three cells", table.rows.all { it.size == 3 })
        assertEquals(listOf("keep", "", "keep2"), table.rows[1])
        assertEquals(listOf("", "", "y"), table.rows[2])
        // A wrong-typed formula is ignored, not a reason to drop a valid cell.
        assertEquals(
            chemCellHtml(ContentElement.ChemElement(smiles = "C")),
            table.rows[3][0]
        )
        assertTrue(
            "the marker must not absorb the wrong-typed field's payload",
            table.rows[3][0].length < 200
        )

        val cellWarnings = file.warnings.filter { it.contains("table cell") }
        assertEquals("one warning per bad cell", 3, cellWarnings.size)
        assertTrue(
            "the array-typed type names row 2, column 2: $cellWarnings",
            cellWarnings.any { it.contains("table cell r2c2") && it.contains("unsupported object type") }
        )
        assertTrue(
            "the object-typed SMILES names row 3, column 1: $cellWarnings",
            cellWarnings.any { it.contains("table cell r3c1") && it.contains("no SMILES") }
        )
        assertTrue(
            "the object-typed type names row 3, column 2: $cellWarnings",
            cellWarnings.any { it.contains("table cell r3c2") && it.contains("unsupported object type") }
        )
    }

    /**
     * A row that is not an array is one bad row, not a fatal parse error. It
     * becomes an empty row with a positional warning; the question and the
     * following rows survive.
     */
    @Test
    fun nonArrayTableRowDropsOnlyThatRow() {
        val json = """
        [
          {
            "question_elements": [
              {"type": "table", "content": [
                {"0": "a"},
                ["kept", "row"]
              ]}
            ],
            "options_elements": {
              "a": [{"type": "text", "content": "Yes"}],
              "b": [{"type": "text", "content": "No"}]
            },
            "answer": "a"
          }
        ]
        """.trimIndent()

        val file = LegacyParser.parse(json)
        val question = file.papers[0].categories[0].questions.single()
        val table = question.elements.filterIsInstance<ContentElement.TableElement>().single()
        assertEquals(listOf(emptyList<String>(), listOf("kept", "row")), table.rows)
        assertTrue(
            "the row warning must name row 1: ${file.warnings}",
            file.warnings.any {
                it.contains("table row r1") && it.contains("not an array")
            }
        )
    }

    /**
     * The block and cell paths share one extraction, so identical content gives
     * identical elements apart from the cell's export-cache slot. A cell never
     * stores a captured PNG: the editor fills it, not the bank.
     */
    @Test
    fun chemBlockAndCellObjectParseToTheSameElementExceptTheDiagram() {
        val content = """
            {"smiles": "CCO", "formula": "C2H6O", "caption": "ethanol",
             "spoken": "a two carbon chain with one hydroxyl group",
             "diagram": "data:image/png;base64,AAAA"}
        """.trimIndent()
        val blockJson = """
        [{"question_elements": [{"type": "chem", "content": $content}],
          "options_elements": {"a": [{"type": "text", "content": "Yes"}],
                               "b": [{"type": "text", "content": "No"}]}, "answer": "a"}]
        """.trimIndent()
        val block = LegacyParser.parse(blockJson).papers[0].categories[0].questions.single()
            .elements.filterIsInstance<ContentElement.ChemElement>().single()

        val cell = LegacyParser.parse(tableCellQuestion("""{"type": "chem", "content": $content}"""))
            .papers[0].categories[0].questions.single()
            .elements.filterIsInstance<ContentElement.TableElement>().single().rows[1][0]
        val cellElement = cellSegments(cell, withPng = false)
            .filterIsInstance<CellSegment.Chem>().single().element

        assertEquals("the block keeps its captured diagram", "data:image/png;base64,AAAA", block.diagram)
        assertEquals("a cell never stores the export cache", "", cellElement.diagram)
        assertEquals("every human field is shared", block.copy(diagram = ""), cellElement)
    }

    /**
     * A cell marker is HTML, so a stored entity reference decodes once when the
     * marker is read back; the block path stores its fields verbatim. Pinning
     * both is deliberate: re-emitting the read element must be byte-stable.
     */
    @Test
    fun literalEntityReferenceInACellDecodesOnceAndStaysStable() {
        val content = """
            {"smiles": "CCO", "formula": "A &amp; B", "caption": "ethanol",
             "spoken": "a two carbon chain"}
        """.trimIndent()
        val blockJson = """
        [{"question_elements": [{"type": "chem", "content": $content}],
          "options_elements": {"a": [{"type": "text", "content": "Yes"}],
                               "b": [{"type": "text", "content": "No"}]}, "answer": "a"}]
        """.trimIndent()
        val block = LegacyParser.parse(blockJson).papers[0].categories[0].questions.single()
            .elements.filterIsInstance<ContentElement.ChemElement>().single()
        assertEquals("the block stores the field verbatim", "A &amp; B", block.formula)

        val cell = LegacyParser.parse(tableCellQuestion("""{"type": "chem", "content": $content}"""))
            .papers[0].categories[0].questions.single()
            .elements.filterIsInstance<ContentElement.TableElement>().single().rows[1][0]
        val cellElement = cellSegments(cell, withPng = false)
            .filterIsInstance<CellSegment.Chem>().single().element
        assertEquals("a marker is HTML: the reference decodes once", "A & B", cellElement.formula)
        assertEquals("re-emitting the read element is stable", cell, chemCellHtml(cellElement))
    }

    /** A reaction SMILES is legal in a cell; the `>` is escaped and comes back. */
    @Test
    fun reactionSmilesInACellIsPreserved() {
        val cell = LegacyParser.parse(
            tableCellQuestion("""{"type": "chem", "content": {"smiles": "CC>>"}}""")
        ).papers[0].categories[0].questions.single()
            .elements.filterIsInstance<ContentElement.TableElement>().single().rows[1][0]
        assertTrue("the marker escapes the arrow: $cell", cell.contains("data-smiles=\"CC&gt;&gt;\""))
        val element = cellSegments(cell, withPng = false)
            .filterIsInstance<CellSegment.Chem>().single().element
        assertEquals("the reaction SMILES survives the marker", "CC>>", element.smiles)
    }

    /** A field just over the cap blanks the cell; just under it is kept. */
    @Test
    fun chemCellFieldCapIsEnforcedAtTheBoundary() {
        val atLimit = "C".repeat(MAX_CELL_CHEM_FIELD_CHARS)
        val under = LegacyParser.parse(
            tableCellQuestion(
                """{"type": "chem", "content": {"smiles": "C", "formula": "$atLimit"}}"""
            )
        )
        val kept = under.papers[0].categories[0].questions.single()
            .elements.filterIsInstance<ContentElement.TableElement>().single().rows[1][0]
        assertTrue("the boundary value is kept", kept.contains(atLimit))

        val over = LegacyParser.parse(
            tableCellQuestion(
                """{"type": "chem", "content": {"smiles": "C", "formula": "${atLimit}C"}}"""
            )
        )
        val dropped = over.papers[0].categories[0].questions.single()
            .elements.filterIsInstance<ContentElement.TableElement>().single().rows[1][0]
        assertEquals("one character over the cap is blanked", "", dropped)
        assertTrue(
            "the cap warning names the position and the limit: ${over.warnings}",
            over.warnings.any {
                it.contains("table cell r2c1") &&
                    it.contains("$MAX_CELL_CHEM_FIELD_CHARS characters")
            }
        )
    }

    /**
     * The field cap alone cannot bound the stored cell: escaping can multiply a
     * quote sixfold, so four individually legal fields can still overflow.
     * The emitted-marker cap catches that before it reaches storage.
     */
    @Test
    fun chemCellMarkerCapCatchesEscapingAmplification() {
        // JSON-escaped quotes: the parsed fields are all quote characters.
        val quotedField = "\\\"".repeat(MAX_CELL_CHEM_FIELD_CHARS)
        val json = tableCellQuestion(
            """{"type": "chem", "content": {
                 "smiles": "C", "formula": "$quotedField",
                 "caption": "$quotedField", "spoken": "$quotedField"}}"""
        )
        val file = LegacyParser.parse(json)
        val cell = file.papers[0].categories[0].questions.single()
            .elements.filterIsInstance<ContentElement.TableElement>().single().rows[1][0]
        assertEquals("the amplified marker is blanked", "", cell)
        assertTrue(
            "the marker cap warning names the position: ${file.warnings}",
            file.warnings.any {
                it.contains("table cell r2c1") && it.contains("chem marker exceeded")
            }
        )
    }

    /** A minimal one-cell table question, so the cell tests stay readable. */
    private fun tableCellQuestion(cell: String): String = """
        [{"question_elements": [{"type": "table", "content": [["Header"], [$cell]]}],
          "options_elements": {"a": [{"type": "text", "content": "Yes"}],
                               "b": [{"type": "text", "content": "No"}]}, "answer": "a"}]
    """.trimIndent()

    /** The sink-driven importer path also emits the root categories. */
    @Test
    fun rootCategoriesStreamThroughImportSink() {
        val categoryIds = mutableListOf<String>()
        val questionIds = mutableListOf<String>()
        val tail = LegacyParser.streamImport(
            ByteArrayInputStream(rootCategoriesJson.toByteArray()),
            object : LegacyParser.ImportStreamSink {
                override fun onPaper(header: LegacyParser.PaperHeader) = Unit
                override fun onCategory(category: com.mcqapp.data.io.CategoryDto) {
                    categoryIds += category.id
                }
                override fun onQuestions(
                    categoryId: String,
                    questions: List<com.mcqapp.data.io.QuestionDto>
                ) {
                    questionIds += questions.map { it.id }
                }
            }
        )
        assertEquals(emptyList<String>(), tail.warnings)
        assertEquals(listOf("c1", "c2"), categoryIds)
        assertEquals(listOf("q1", "q2"), questionIds)
    }
}
