package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the image-pick what's-new demo scene (id: image_pick).
 *
 * The scene redraws the editor's image-insert flow out of its own composables,
 * so nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on the real editor strings the editor chrome and
 * image block use, and on the fidelity fixes the review found: the form scrolls
 * in its viewport, the top bar has no Save/Delete icons, the menu is a staged
 * popup above the button, Pick opens a gallery panel before any preview, and
 * the field holds a data-URI value after a pick. The string files
 * are also checked for one-for-one en/hi key parity so the demo never ships a
 * missing translation.
 */
class WhatsNewImagePickDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/ImagePickDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealEditorPickCopy() {
        val scene = source()
        // The scene is the main editor screen: it shows the editor chrome and
        // the real block/image controls (Add block -> Image block -> Pick).
        assertTrue("the scene must use the Add block control", scene.contains("R.string.add_block"))
        assertTrue("the scene must label the question section", scene.contains("R.string.question"))
        assertTrue("the scene must use the image block label", scene.contains("R.string.image"))
        assertTrue("the scene must label the image URL field", scene.contains("R.string.image_url"))
        assertTrue("the scene must use the Pick action", scene.contains("R.string.pick"))
    }

    @Test
    fun theSceneShowsTheInAppPickOnly() {
        val scene = source()
        // Picking uses the system gallery, but the demo must never launch a
        // real picker or activity; it shows only the in-app controls and preview.
        assertFalse("the scene must not launch a gallery picker", scene.contains("GetContent"))
        assertFalse("the scene must not use an activity result launcher", scene.contains("rememberLauncherForActivityResult"))
        assertFalse("the scene must not use an activity contract", scene.contains("ActivityResultContracts"))
        assertFalse("the scene must not open a document picker", scene.contains("OpenDocument"))
        assertFalse("the scene must not start an activity", scene.contains("startActivity"))
    }

    @Test
    fun theSceneEndsOnTheImagePreview() {
        val scene = source()
        // The final frame is the explanatory frame: image block attached, image
        // picked, preview visible, finger hidden.
        assertTrue("final frame must attach the image block", scene.contains("imageBlockAdded = true"))
        assertTrue("final frame must show the picked image", scene.contains("picked = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        // The preview frame draws an unlabelled image glyph, as the real
        // drawn bitmap does — no invented preview label text.
        assertFalse("the preview must not carry a text label", scene.contains("demo_image_pick_preview_label"))
        assertTrue("the preview must draw the image glyph", scene.contains("Icons.Default.Image"))
        // Between the Pick tap and the preview, a gallery panel stands in
        // for the system picker the real editor opens.
        val script = scene.substringAfter("script = {")
        val pickStep = script.substringAfter("TARGET_PICK").substringBefore("picked = true")
        assertTrue("the gallery must open on the Pick tap", pickStep.contains("galleryOpen = true"))
        assertTrue("the gallery must close before the preview", pickStep.contains("galleryOpen = false"))
    }

    @Test
    fun theTopBarCarriesNoSaveOrDeleteIcon() {
        val scene = source()
        val topBar = scene.substringAfter("private fun EditorTopBar()").substringBefore("private fun BlockRow")
        // The real editor top bar is Back, the queue position and Prev/Next
        // only: Save and Delete are bottom-row actions, and this scene keeps
        // them out altogether.
        assertTrue("the top bar must keep Back", topBar.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        assertFalse("the top bar must not draw a delete icon", topBar.contains("Icons.Default.Delete"))
        assertFalse("the top bar must not draw a save check icon", topBar.contains("Icons.Default.Check"))
    }

    @Test
    fun theSceneIsDrawnAsAPlainEditorScreen() {
        val scene = source()
        // The real editor is a plain full-width screen, not a rounded bordered
        // "phone" surface.
        assertFalse("the scene must not draw a rounded phone border", scene.contains("MaterialTheme.shapes.medium"))
        assertFalse(
            "the scene must not draw its own outline border",
            scene.contains("BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)")
        )
    }

    @Test
    fun theImageFieldHoldsADataUriValue() {
        val scene = source()
        // The real field stores the encoded image as a data URI, so the scene's
        // value is the same kind of value rather than a file name.
        val en = File("src/main/res/values/strings_demo_image_pick.xml").readText()
        assertTrue(
            "the picked value must be a data URI",
            en.contains("data:image/png;base64,")
        )
        assertFalse("the picked value must not be a file name", en.contains("cell-diagram.jpg"))
        assertFalse("the picked value must not end in a taught-wrong ellipsis", en.contains("AAAANSUhEUg…"))
        assertTrue(
            "the scene must read the shared string for the field value",
            scene.contains("R.string.demo_image_pick_sample_name")
        )
    }

    @Test
    fun theSceneFitsTheStageWithTheMenuAsAPopup() {
        val scene = source()
        // The form body scrolls in its own DemoScroll viewport inside the
        // fixed stage; the menu is a popup card anchored to the Add block
        // button by measured bounds (staged above it so it stays on stage),
        // so it covers content instead of pushing the form down.
        assertTrue("the form body must scroll", scene.contains(".viewport(scroll)"))
        assertTrue("the script must scroll to targets", scene.contains("scrollToTarget(targets, TARGET_PICK)"))
        assertTrue(scene.contains("R.string.assign_to_passage"))
        assertTrue(scene.contains("R.string.no_passage"))
        assertFalse("the dead local scale math must be gone", scene.contains("rootWidth"))
        assertFalse(
            "the scene must not reserve room with a fixed spacer",
            scene.contains("BLOCK_MENU_RESERVE")
        )
        assertTrue(
            "the menu must be drawn as a popup card",
            scene.contains("AddBlockMenuCard(targets = targets)")
        )
        // The menu is a sibling of the form, not a child of the form column,
        // and it is anchored to the button the scene measured.
        val anchor = scene.indexOf("onGloballyPositioned { addButtonBounds = it.boundsInRoot() }")
        val overlay = scene.indexOf("AddBlockMenuCard(targets = targets)")
        assertTrue("the scene must measure the Add block button", anchor > 0)
        assertTrue(
            "the menu must be drawn after the button it anchors to",
            anchor < overlay
        )
        assertTrue(
            "the menu must sit above the button by measured bounds",
            scene.contains("rootBounds.bottom - addButtonBounds.top")
        )
        // The preview section of the editor is cut from this scene to keep the
        // natural height near the stage height.
        assertFalse("the scene must not draw the editor's preview section", scene.contains("R.string.preview"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_image_pick.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_image_pick_hi.xml")
        val expected = setOf(
            "demo_image_pick_title",
            "demo_image_pick_body",
            "demo_image_pick_demo_description",
            "demo_image_pick_question_text",
            "demo_image_pick_category",
            "demo_image_pick_sample_name",
            "demo_image_pick_gallery_label"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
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
