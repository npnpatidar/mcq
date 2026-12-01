package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Structural guards for the accessibility findings. These cannot be exercised
 * from the JVM suite (no Compose test harness is available on this host), so
 * they assert the properties in the source instead of at runtime.
 */
class UiAccessibilityTest {

    private fun source(path: String): String {
        val file = File("src/main/java/com/mcqapp/$path")
        assertTrue("missing: ${file.absolutePath}", file.isFile)
        return file.readText()
    }

    /**
     * The suspended row's two actions deliberately draw in 40 dp boxes (see
     * `SuspendedRow`): the owner asked for that density, and the system still
     * expands the hit region to about 48 dp. They are named by test tag rather
     * than by file, so every other shrunken control is still an offender.
     */
    private val sub48ExemptTags = listOf("study-suspended-unsuspend-", "study-suspended-delete-")

    @Test
    fun studyOptionsAreAnnouncedAsCheckboxes() {
        val study = source("ui/study/StudyScreen.kt")
        assertTrue("option rows must expose a role", study.contains("Role.Checkbox"))
        assertTrue("option rows must expose a state description", study.contains("stateDescription"))
        assertTrue(
            "a bare clickable row is not announced as selectable",
            !study.contains(".clickable(enabled = !revealed)")
        )
    }

    @Test
    fun noFocusableControlDoesNothing() {
        // A focusable, unlabelled button that does nothing was read as a
        // broken control by screen readers.
        val offenders = walk("ui").filter { file ->
            Regex("""IconButton\(onClick = \{\}\)""").containsMatchIn(file.readText())
        }
        assertTrue("no-op IconButton still present: $offenders", offenders.isEmpty())
    }

    /**
     * A button's own modifier may not lay it out below 48 dp, wherever its
     * size sits in the modifier chain. Material's minimum-interactive-size
     * modifier only reserves 48 dp for a control that asks for less, and these
     * buttons drop even that reservation, so a `Modifier.size(32.dp)` here is
     * a real 32 dp button — the platform's hit-region expansion is the only
     * thing left holding the target open.
     *
     * The suspended row's two actions are the deliberate exception: the owner
     * asked for that row's 40 dp density (see SuspendedRow), and the system
     * still expands their hit region to about 48 dp. They are exempted by test
     * tag rather than by file, so any other button that shrinks is caught.
     */
    @Test
    fun touchTargetsAreNotSmallerThanTheMinimum() {
        val offenders = walk("ui").flatMap { file ->
            subMinimumIconButtonSizes(file.readText()).map { "${file.name}: $it" }
        }
        assertTrue("sub-48dp control found: $offenders", offenders.isEmpty())
    }

    /** Guards the guard: a size on its own line must not slip past the scan. */
    @Test
    fun theTouchTargetGuardSeesMultiLineModifiers() {
        val sample = """
            IconButton(
                onClick = { },
                modifier = Modifier
                    .size(40.dp)
                    .testTag("anywhere")
            ) { Icon(Icons.Filled.Delete, null, Modifier.size(24.dp)) }
        """.trimIndent()
        assertEquals(listOf(40), iconButtonSizes(sample).map { it.second })
    }

    /** `modifier` may be the call's first argument, not just a later one. */
    @Test
    fun theTouchTargetGuardFindsModifierAsTheFirstArgument() {
        val sample = """IconButton(modifier = Modifier.size(40.dp), onClick = { }) { }"""
        assertEquals(listOf(40), iconButtonSizes(sample).map { it.second })
    }

    /** A comment between arguments must not hide the `modifier` after it. */
    @Test
    fun theTouchTargetGuardFindsModifierAfterACommentBetweenArguments() {
        val sample = """
            IconButton(
                onClick = { },
                // Enabled even with no card, so the menu stays reachable.
                modifier = Modifier
                    .testTag("study-card-actions")
                    .size(30.dp)
            ) { }
        """.trimIndent()
        assertEquals(listOf(30), iconButtonSizes(sample).map { it.second })
    }

    /** The allowlist exempts the tagged row actions and nothing else. */
    @Test
    fun theTouchTargetAllowlistExemptsOnlyTheTaggedSuspendedRowActions() {
        val tagged = """
            IconButton(
                onClick = { },
                modifier = Modifier
                    .size(40.dp)
                    .testTag("study-suspended-delete-" + id)
            ) { }
        """.trimIndent()
        assertTrue(
            "the deliberate row action must stay exempt",
            subMinimumIconButtonSizes(tagged).isEmpty()
        )
        val elsewhere = tagged.replace("study-suspended-delete-", "browse-row-delete-")
        assertEquals(
            "the same size must be reported once the exempt tag is gone",
            listOf("40 dp"),
            subMinimumIconButtonSizes(elsewhere)
        )
    }

    @Test
    fun renderedImagesAreDescribed() {
        val offenders = walk("ui").flatMap { file ->
            Regex("""QuestionImage\((?:[^)]*\n)*?\)""")
                .findAll(file.readText())
                .map { it.value }
                .filter { !it.contains("contentDescription") }
                .map { file.name }
                .toList()
        }
        assertTrue("QuestionImage without a description: $offenders", offenders.isEmpty())
    }

    @Test
    fun noDeadQuestionImageCallRemains() {
        val results = source("ui/results/ResultsScreen.kt")
        assertFalse(results.contains("QuestionImage(src = null"))
    }

    @Test
    fun formulaEditorWebViewSpeaksItsCurrentValue() {
        val editor = source("ui/editor/MathLiveEditor.kt")
        assertTrue(
            "the WebView must have a spoken description",
            editor.contains(".semantics { contentDescription = editorDescription }")
        )
        assertTrue(
            "the description must include the current LaTeX",
            editor.contains("R.string.a11y_formula_editor_value")
        )
        assertTrue(
            "the description must track the pushed value without remounting",
            editor.contains("spokenLatex.value = initialLatex")
        )
        assertFalse(
            "merging descendants hides MathLive's keyboard keys",
            editor.contains("mergeDescendants = true")
        )
        // The label is modifier-only: the keyed WebView must not be remounted.
        assertTrue("JS bridge must stay intact", editor.contains("addJavascriptInterface"))
        assertTrue("teardown must stay intact", editor.contains("onRelease ="))
    }

    @Test
    fun richContentPreviewWebViewHasASpokenLabel() {
        val content = source("util/ContentElements.kt")
        assertTrue(
            "the rendered-content WebView must be one labelled node",
            content.contains(".semantics(mergeDescendants = true) { contentDescription")
        )
        assertTrue(
            "the label must be a string resource",
            content.contains("R.string.a11y_rich_content")
        )
        assertTrue("the height bridge must stay intact", content.contains("CONTENT_HEIGHT_BRIDGE"))
    }

    @Test
    fun chartCardsUseTestTagsAsTagsNotDescriptions() {
        val kit = source("ui/stats/charts/ChartKit.kt")
        assertFalse(
            "a test tag read aloud as a label is the bug being fixed",
            kit.contains("contentDescription = testTag")
        )
        assertTrue("the tag must move to a real test tag", kit.contains(".testTag(testTag)"))
        assertTrue("ChartCard must accept a human-readable description", kit.contains("description: String? = null"))
    }

    @Test
    fun everyCanvasChartExposesASpokenSummary() {
        val charts = listOf(
            "StackedBarChart.kt",
            "LineChart.kt",
            "HeatmapChart.kt",
            "MiniCharts.kt"
        )
        charts.forEach { name ->
            val text = source("ui/stats/charts/$name")
            assertTrue("$name must build a chart summary", text.contains("chartSummary("))
            assertTrue(
                "$name must expose the summary through semantics",
                text.contains(".semantics { contentDescription = summary }")
            )
        }
    }

    @Test
    fun chartSummariesUseLocalisedFormatStrings() {
        val strings = File("src/main/res/values/strings.xml").readText()
        listOf(
            "a11y_chart_summary", "a11y_chart_point", "a11y_chart_series_points",
            "a11y_chart_bar", "a11y_chart_line",
            "a11y_chart_calendar", "a11y_chart_donut", "a11y_chart_calibration",
            "a11y_chart_more", "a11y_chart_n_reviews"
        ).forEach { name ->
            assertTrue("missing localised string $name", strings.contains("name=\"$name\""))
        }
        assertTrue("the summary needs format args", strings.contains("name=\"a11y_chart_summary\">%1\$s. %2\$s"))
        assertTrue(
            "a named series needs a label and its points",
            strings.contains("name=\"a11y_chart_series_points\">%1\$s: %2\$s")
        )
    }

    @Test
    fun chartSummariesNameEverySeriesAndGuardAllRoles() {
        val line = source("ui/stats/charts/LineChart.kt")
        assertFalse(
            "a first-only fold drops every series after the first",
            line.contains("firstNotNullOfOrNull")
        )
        assertTrue(
            "each series must be spoken with its own name and points",
            line.contains("ChartSeriesSummary(name, points)")
        )
        val kit = source("ui/stats/charts/ChartKit.kt")
        listOf("primary", "tertiary", "secondary", "error", "outline", "inversePrimary")
            .forEach { role ->
                assertTrue(
                    "$role must go through the non-text contrast guard",
                    Regex("""chartSeriesColor\(\s*MaterialTheme\.colorScheme\.$role,""")
                        .containsMatchIn(kit)
                )
            }
    }

    @Test
    fun verdictColoursComeFromThePalette() {
        // Hardcoded light-theme hexes paired badly with dark mode.
        // The palette itself is the one place these values belong.
        val palette = "ui/theme/VerdictColors.kt"
        val offenders = walk("ui").filterNot { it.invariantSeparatorsPath.endsWith(palette) }
            .filter { file ->
                Regex("""0xFFC8E6C9|0xFFFFCDD2|0xFF2E7D32|0xFFC62828|0xFFE65100|0xFFA5D6A7|0xFFFFCC80""")
                    .containsMatchIn(file.readText())
            }
        assertTrue("hardcoded verdict colours remain: $offenders", offenders.isEmpty())
        assertTrue(source("ui/theme/VerdictColors.kt").contains("fun verdictColors()"))
    }

    /**
     * The icon-button calls in [text] that lay the button out below 48 dp, as
     * "40 dp" reports, minus the deliberate [sub48ExemptTags] actions.
     */
    private fun subMinimumIconButtonSizes(text: String): List<String> =
        iconButtonSizes(text)
            .filter { (arguments, dp) -> dp < 48 && sub48ExemptTags.none(arguments::contains) }
            .map { (_, dp) -> "$dp dp" }

    /**
     * The sizes an [IconButton] or [IconToggleButton] call sets in its own
     * `modifier`, paired with that call's argument text. The argument text
     * runs from the call's opening paren to its matching one, so the
     * `Modifier.size(24.dp)` of the glyph drawn *inside* the button is not
     * mistaken for the button's own size. Comments are stripped first, because
     * a comment between arguments otherwise hides a modifier that follows it.
     * The modifier may be the first argument or sit anywhere later.
     */
    private fun iconButtonSizes(text: String): List<Pair<String, Int>> {
        val code = withoutComments(text)
        val call = Regex("""\b(?:IconButton|IconToggleButton)\s*\(""")
        val size = Regex("""\.(?:size|width|height)\((\d+)\.dp\)""")
        return call.findAll(code).flatMap { match ->
            val close = matchingParen(code, match.range.last) ?: return@flatMap emptySequence()
            val arguments = code.substring(match.range.last, close)
            val modifier = Regex("""\bmodifier\s*=""").find(arguments)
                ?: return@flatMap emptySequence()
            size.findAll(arguments.substring(modifier.range.last + 1))
                .map { arguments to it.groupValues[1].toInt() }
        }.toList()
    }

    /**
     * [text] without its comments. Quote-aware, so a comment marker inside a
     * string or char literal is left alone; Kotlin's `"""` raw strings are
     * skipped whole, as they may contain either marker.
     */
    private fun withoutComments(text: String): String {
        val out = StringBuilder(text.length)
        var index = 0
        var quote: Char? = null
        while (index < text.length) {
            val char = text[index]
            val next = text.getOrNull(index + 1)
            when {
                quote != null -> {
                    out.append(char)
                    if (char == '\\' && next != null) {
                        out.append(next)
                        index++
                    } else if (char == quote) {
                        quote = null
                    }
                }
                char == '"' && next == '"' && text.getOrNull(index + 2) == '"' -> {
                    val end = text.indexOf("\"\"\"", index + 3)
                    val stop = if (end < 0) text.length else end + 3
                    out.append(text, index, stop)
                    index = stop
                    continue
                }
                char == '"' || char == '\'' -> {
                    quote = char
                    out.append(char)
                }
                char == '/' && next == '/' -> {
                    while (index < text.length && text[index] != '\n') index++
                    continue
                }
                char == '/' && next == '*' -> {
                    index += 2
                    while (index < text.length &&
                        !(text[index] == '*' && text.getOrNull(index + 1) == '/')
                    ) {
                        index++
                    }
                    index += 2
                    continue
                }
                else -> out.append(char)
            }
            index++
        }
        return out.toString()
    }

    /** The index of the `)` matching the `(` at [open], or null if unbalanced. */
    private fun matchingParen(text: String, open: Int): Int? {
        var depth = 0
        for (index in open until text.length) {
            when (text[index]) {
                '(' -> depth++
                ')' -> if (--depth == 0) return index
            }
        }
        return null
    }

    private fun walk(dir: String): List<File> =
        File("src/main/java/com/mcqapp/$dir").walkTopDown().filter { it.extension == "kt" }.toList()
}
