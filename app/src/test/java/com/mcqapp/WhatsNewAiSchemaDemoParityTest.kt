package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the AI schema generator what's-new demo.
 *
 * The scene redraws the schema generator screen out of its own composables,
 * so nothing structural pins that redraw to what actually ships. These read
 * the source and the string resources instead and anchor on stable names: the
 * real AI-schema strings the generator uses, the demo-target ids the script
 * taps, and the fidelity fixes the review found. The invented schema preview
 * and the invented character count are gone: the scene reads both from the
 * app's own [com.mcqapp.domain.ai.AiSchemaGenerator].
 */
class WhatsNewAiSchemaDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/AiSchemaDemo.kt").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): List<String> =
        Regex("""<string name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()

    @Test
    fun theSceneUsesTheRealAiSchemaGeneratorStrings() {
        val scene = source()
        // The demo mirrors the real generator: question type, content block
        // toggles, the size line, the schema output label, and the actions.
        assertTrue(scene.contains("R.string.ai_schema_question_type"))
        assertTrue(scene.contains("R.string.ai_schema_kind_flashcards"))
        assertTrue(scene.contains("R.string.ai_schema_kind_mcq"))
        assertTrue(scene.contains("R.string.ai_schema_kind_mixed"))
        assertTrue(scene.contains("R.string.ai_schema_blocks"))
        assertTrue(scene.contains("R.string.ai_schema_block_text_always"))
        assertTrue(scene.contains("R.string.ai_schema_block_table"))
        assertTrue(scene.contains("R.string.ai_schema_block_math"))
        assertTrue(scene.contains("R.string.ai_schema_block_image"))
        assertTrue(scene.contains("R.string.ai_schema_block_chem"))
        assertTrue(scene.contains("R.string.ai_schema_size"))
        assertTrue(scene.contains("R.string.ai_schema_output_schema"))
        assertTrue(scene.contains("R.string.ai_schema_copy_schema"))
        assertTrue(scene.contains("R.string.ai_schema_save"))
        // The neighbouring Settings sections keep their real titles.
        assertTrue(scene.contains("R.string.settings_section_tests"))
        assertTrue(scene.contains("R.string.settings_section_study"))
    }

    @Test
    fun theOutputAndSizeComeFromTheRealGenerator() {
        val scene = source()
        // The invented schema preview (a root "blocks" array the generator
        // never emits) and the invented character count are both gone: the
        // scene reads the app's own generator.
        assertTrue(
            "the scene must build its output with the real generator",
            scene.contains("AiSchemaGenerator.generate(")
        )
        assertTrue(
            "the scene must read the real character count",
            scene.contains("generated.characterCount")
        )
        assertTrue(
            "the schema card must show the generated schema's own keys",
            scene.contains("generated.schema.take(SCHEMA_PREVIEW_CHARS)")
        )
        assertFalse(
            "the preview must not append an invented ellipsis character",
            scene.contains("SCHEMA_PREVIEW_CHARS) +")
        )
        assertFalse(
            "the scene must not invent a schema preview",
            scene.contains("demo_ai_schema_preview_")
        )
        assertFalse(
            "the scene must not hardcode a character count",
            scene.contains("1248") || scene.contains("986")
        )
        val en = res("values/strings_demo_ai_schema.xml")
        val hi = res("values-hi/strings_demo_ai_schema_hi.xml")
        assertFalse(
            "the string files must not carry an invented preview",
            en.contains("demo_ai_schema_preview_") || hi.contains("demo_ai_schema_preview_")
        )
        // The preview is the generator's own output, never a copy: the string
        // files carry no schema literal, so an invented root cannot ship as
        // demo copy. The real control's own string is ai_schema_blocks, so the
        // bare word is not banned here — the positive pin above (the scene
        // reads generated.schema) is what covers the invented root.
        assertFalse(
            "the string files must not carry a schema literal",
            en.contains("{\"") || hi.contains("{\"")
        )
    }

    @Test
    fun theSettingsSectionsKeepTheRealOrder() {
        val scene = source()
        // The real Settings order is Appearance, Tests, Study, Backup & data,
        // AI question schemas, What's new.
        val appearance = scene.indexOf("R.string.settings_section_appearance")
        val tests = scene.indexOf("R.string.settings_section_tests")
        val study = scene.indexOf("R.string.settings_section_study")
        val backup = scene.indexOf("R.string.settings_section_backup_data")
        val ai = scene.indexOf("R.string.ai_schema_settings_title")
        val whatsNew = scene.indexOf("R.string.whats_new_settings_label")
        assertTrue(
            "the scene must draw all six sections",
            listOf(appearance, tests, study, backup, ai, whatsNew).all { it > 0 }
        )
        assertTrue("Appearance must come before Tests", appearance < tests)
        assertTrue("Tests must come before Study", tests < study)
        assertTrue("Study must come before Backup & data", study < backup)
        assertTrue("Backup & data must come before AI question schemas", backup < ai)
        assertTrue("AI question schemas must come before What's new", ai < whatsNew)
        // The Tests/Study titles are the real Settings section strings, not
        // demo-local mirrors.
        assertFalse(scene.contains("demo_ai_schema_settings_tests"))
        assertFalse(scene.contains("demo_ai_schema_settings_study"))
    }

    @Test
    fun theActionRowsMirrorTheRealScreen() {
        val scene = source()
        // The real screen pairs Copy schema with Copy all, then Copy prompt
        // with Save, and keeps a full-width Share.
        assertTrue(scene.contains("R.string.ai_schema_copy_all"))
        assertTrue(scene.contains("R.string.ai_schema_copy_prompt"))
        assertTrue(scene.contains("R.string.ai_schema_share"))
        val copySchema = scene.indexOf("R.string.ai_schema_copy_schema")
        val copyAll = scene.indexOf("R.string.ai_schema_copy_all")
        val copyPrompt = scene.indexOf("R.string.ai_schema_copy_prompt")
        val save = scene.indexOf("R.string.ai_schema_save")
        assertTrue("Copy schema must pair with Copy all", copySchema < copyAll)
        assertTrue("Copy prompt must pair with Save", copyPrompt < save)
    }

    @Test
    fun theContainersCardStandsBetweenBlocksAndSize() {
        val scene = source()
        // The real order is Blocks, then the Containers card (papers and
        // categories in, passages out, questions always), then the size line.
        assertTrue(scene.contains("R.string.ai_schema_containers"))
        assertTrue(scene.contains("R.string.ai_schema_include_papers"))
        assertTrue(scene.contains("R.string.ai_schema_include_categories"))
        assertTrue(scene.contains("R.string.ai_schema_include_passages"))
        assertTrue(scene.contains("R.string.ai_schema_questions_always"))
        val blocks = scene.indexOf("R.string.ai_schema_blocks")
        val containers = scene.indexOf("R.string.ai_schema_containers")
        val size = scene.indexOf("R.string.ai_schema_size")
        assertTrue("Blocks must come before Containers", blocks in 0 until containers)
        assertTrue("Containers must come before the size line", containers in 0 until size)
    }

    @Test
    fun theBlockChipsAreOneRowAndTheSectionCardsUseTheRealTokens() {
        val scene = source()
        // The real control card keeps one horizontally-scrollable row of five
        // chips, so the scene must not split them into two rows. The blocks
        // row's state is hoisted so the script can scroll Math into view
        // before tapping it, as a learner must on a narrow screen.
        assertTrue(
            "the kind chip row must scroll horizontally",
            scene.contains("horizontalScroll(rememberScrollState())")
        )
        assertTrue(
            "the blocks chip row must scroll with the hoisted state",
            scene.contains("horizontalScroll(blocksRowScroll)")
        )
        assertTrue(
            "the script must scroll the blocks row to Math before tapping",
            scene.contains("blocksRowScroll.animateScrollTo")
        )
        // Both scrolling bodies ride DemoScroll viewports inside the stage.
        assertTrue("the generator body must scroll", scene.contains(".viewport(scroll)"))
        assertTrue(
            "the script must scroll to the copy action before tapping it",
            scene.contains("scrollToTarget(targets, TARGET_COPY)")
        )
        // The real section is a default Card with 16 dp padding and a plain
        // titleSmall title.
        assertFalse(
            "the section cards must not use the low container colour",
            scene.contains("surfaceContainerLow,\n                modifier = Modifier.fillMaxWidth()") ||
                scene.contains("containerColor = MaterialTheme.colorScheme.surfaceContainerLow")
        )
        assertTrue(
            "the section padding must be 16 dp",
            scene.contains("Modifier.padding(16.dp)")
        )
        assertFalse(
            "the section title must not be SemiBold",
            scene.contains("fontWeight = FontWeight.SemiBold")
        )
        // The size line uses the real screen's labelMedium, not labelSmall
        // (scoped to the size line: the containers card's "always included"
        // line is labelSmall on the real screen too).
        val sizeLine = scene.substringAfter("R.string.ai_schema_size")
            .substringBefore("demoTarget(targets, TARGET_SIZE)")
        assertTrue(
            "the size line must use labelMedium",
            sizeLine.contains("style = MaterialTheme.typography.labelMedium")
        )
        assertFalse(
            "the size line must not use labelSmall",
            sizeLine.contains("style = MaterialTheme.typography.labelSmall")
        )
    }

    @Test
    fun theSceneTargetsTheMathToggleTheSizeLineAndCopyAction() {
        val scene = source()
        assertTrue(
            "math toggle must be a demo target",
            scene.contains("demoTarget(targets, TARGET_MATH)")
        )
        assertTrue(
            "the size line must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SIZE)")
        )
        assertTrue(
            "copy schema action must be a demo target",
            scene.contains("demoTarget(targets, TARGET_COPY)")
        )
    }

    @Test
    fun theFinalFrameShowsToggledOutputWithCopySaveVisible() {
        val scene = source()
        // The explanatory frame holds the end state: Math on, finger hidden,
        // and the actions present in the layout.
        assertTrue("final frame must turn Math on", scene.contains("mathOn = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("scene must show the Copy schema action", scene.contains("R.string.ai_schema_copy_schema"))
        assertTrue("scene must show the Save action", scene.contains("R.string.ai_schema_save"))
    }

    @Test
    fun theSceneTogglesMathToUpdateTheOutput() {
        val scene = source()
        // The script turns Math on mid-demo so the size visibly updates.
        assertTrue("script must toggle Math on", scene.contains("mathOn = true"))
        assertTrue("script must start with Math off", scene.contains("mathOn = false"))
        assertTrue(
            "the output must be derived from the Math toggle",
            scene.contains("remember(mathOn)")
        )
    }

    @Test
    fun theCopiedConfirmationIsASnackbar() {
        val scene = source()
        // The real screen sends a snackbar, so the copy confirmation is drawn
        // as one, not as an inline line of coloured text.
        assertTrue(
            "the copy confirmation must be drawn as a snackbar",
            scene.contains("R.string.ai_schema_schema_copied") && scene.contains("inverseSurface")
        )
        assertFalse(
            "the copy confirmation must not be an inline coloured line",
            scene.contains("color = MaterialTheme.colorScheme.primary,\n                    fontWeight = FontWeight.Medium")
        )
    }

    @Test
    fun theSceneDoesNotUseRealClipboardOrFilePicker() {
        val scene = source()
        assertFalse("the scene must not use a system chooser", scene.contains("createChooser"))
        assertFalse("the scene must not use a document picker", scene.contains("ActivityResultContracts"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
        assertFalse("the scene must not touch the clipboard", scene.contains("ClipboardManager"))
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames(res("values/strings_demo_ai_schema.xml"))
        val hi = stringNames(res("values-hi/strings_demo_ai_schema_hi.xml"))
        val expected = listOf(
            "demo_ai_schema_title",
            "demo_ai_schema_body",
            "demo_ai_schema_demo_description"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
        assertTrue(
            "demo string prefix must be demo_ai_schema_",
            en.isNotEmpty() && en.all { it.startsWith("demo_ai_schema_") }
        )
    }

    /**
     * Round 9: every tap the finger makes must answer with a visible state
     * change, and must land on a registered demo target.
     *
     * The finger is theatre — it dispatches no touch — so the scene's own
     * script is what has to produce the real control's effect. A tap the script
     * does not answer with a state change, or a tap the finger makes without
     * first moving onto the control it stands for, is a defect
     * (SCRIPT_FIDELITY_BRIEF.md, round 9).
     */
    @Test
    fun everyScriptTapMovesOntoARegisteredTargetAndChangesTheState() {
        val scene = source()
        // The target names the scene registers: a constant, a named argument
        // that binds a parameter to one (`fieldTarget = TARGET_OPTION_A`), or a
        // literal at the call site.
        val bindings = HashMap<String, MutableSet<String>>()
        fun bind(name: String, value: String) {
            bindings.getOrPut(name) { mutableSetOf() }.add(value)
        }
        Regex("""(?:const )?val (\w+)\s*(?::\s*String\s*)?=\s*("[^"]*"|\w+)""")
            .findAll(scene)
            .forEach { bind(it.groupValues[1], it.groupValues[2]) }
        Regex("""(?<![.\w])(\w+)\s*=\s*(TARGET_\w+)""").findAll(scene)
            .forEach { bind(it.groupValues[1], it.groupValues[2]) }
        Regex("""(?<![.\w])(\w+)\s*=\s*("[^"]*")""").findAll(scene)
            .forEach { bind(it.groupValues[1], it.groupValues[2]) }
        fun resolve(token: String, depth: Int = 0): Set<String> {
            if (depth > 4) return emptySet()
            if (token.startsWith("\"")) return setOf(token.removeSurrounding("\""))
            return bindings[token]?.flatMap { resolve(it, depth + 1) }?.toSet() ?: emptySet()
        }
        val registered = Regex("""demoTarget\([^)]*\)""")
            .findAll(scene)
            .flatMap { match ->
                val token = match.value.split(",").last().trim().removeSuffix(")")
                resolve(token)
            }
            .toSet()

        // The script body only: the final frame parks a state without any tap,
        // so its assignments are not answers to a tap.
        val script = scene.substringAfter("script = {").substringBefore("\n    )")
        val statements = script.split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("//") }
        val tapIndexes = statements.withIndex().filter { it.value == "finger.tap()" }.map { it.index }
        assertTrue("the script must tap the scene's controls", tapIndexes.isNotEmpty())
        tapIndexes.forEachIndexed { position, tap ->
            // The finger must have moved onto a registered target since the
            // previous tap (or since the script began).
            val previous = if (position == 0) 0 else tapIndexes[position - 1] + 1
            val movedOntoTarget = statements.subList(previous, tap).any { line ->
                val target = Regex("""finger\.moveTo\(targets\.center\((\w+)\)\)""").find(line)?.groupValues?.get(1)
                target != null && resolve(target).any { it in registered }
            }
            assertTrue(
                "tap $position: the finger must move onto a registered target before it taps",
                movedOntoTarget
            )
            // And the script must answer it with a state change before the next
            // tap (or before the script ends).
            val nextTap = tapIndexes.getOrNull(position + 1) ?: statements.size
            val answered = statements.subList(tap + 1, nextTap).any { line ->
                !line.startsWith("val ") && !line.startsWith("var ") &&
                    Regex("""^[a-zA-Z_][\w.]*\s*=\s*[^=]""").containsMatchIn(line)
            }
            assertTrue("tap $position: the script must change the scene's state", answered)
        }
    }
}
