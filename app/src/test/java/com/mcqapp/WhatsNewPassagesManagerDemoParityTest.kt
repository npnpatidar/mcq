package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the passages-manager what's-new demo.
 *
 * The scene redraws real screens out of its own composables, and nothing
 * structural pins that redraw to what actually ships. These read the source
 * and anchor on the stable string names the real Library, Passages and editor
 * screens use, plus the en/hi key parity for the demo's own strings.
 */
class WhatsNewPassagesManagerDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneStartsAtLibraryAndUsesRealLabels() {
        val scene = source("PassagesManagerDemo.kt")
        // Starts on the Library screen and reaches Passages through the menu.
        assertTrue("the scene must use the real Library title", scene.contains("R.string.mcq_app"))
        assertTrue("the scene must use the real menu label", scene.contains("R.string.menu"))
        assertTrue("the scene must use the real open-menu description", scene.contains("R.string.open_menu"))
        assertTrue("the scene must use the real Passages label", scene.contains("R.string.passages"))
    }

    @Test
    fun theSceneUsesTheRealPassagesManagerLabels() {
        val scene = source("PassagesManagerDemo.kt")
        // The real Passages screen scope trigger and row labels.
        assertTrue(
            "the scene must use the real All papers scope label",
            scene.contains("R.string.search_filter_all_papers")
        )
        assertTrue(
            "the scene must use the real passage member count label",
            scene.contains("R.string.passage_member_count")
        )
        assertTrue(
            "the scene must use the real show-questions label",
            scene.contains("R.string.show_passage_questions")
        )
        assertTrue(
            "the scene must use the real hide-questions label",
            scene.contains("R.string.hide_passage_questions")
        )
        assertTrue("the scene must use the real editor index label", scene.contains("R.string.editor_index"))
        // The real add/open-passage controls.
        assertTrue("the scene must use the real new-passage label", scene.contains("R.string.new_passage"))
        assertTrue("the scene must use the real passage-title label", scene.contains("R.string.passage_title"))
        assertTrue("the scene must use the real save label", scene.contains("R.string.save"))
    }

    @Test
    fun theSceneTargetsTheMenuPassagesExpandAndAddActions() {
        val scene = source("PassagesManagerDemo.kt")
        assertTrue("menu must be a demo target", scene.contains("demoTarget(targets, TARGET_MENU)"))
        assertTrue(
            "Passages drawer row must be a demo target",
            scene.contains("demoTarget(targets, TARGET_PASSAGES_DRAWER)")
        )
        assertTrue(
            "show-questions control must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SHOW_QUESTIONS)")
        )
        assertTrue(
            "add-passage FAB must be a demo target",
            scene.contains("demoTarget(targets, TARGET_ADD_PASSAGE)")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    @Test
    fun theHindiTitleMatchesTheRealPassagesScreen() {
        val scene = source("PassagesManagerDemo.kt")
        val hi = File("src/main/res/values-hi/strings_demo_passages_manager_hi.xml").readText()
        val real = File("src/main/res/values-hi/strings_hi_3.xml").readText()
        // The demo card title must be the real Passages screen's own Hindi
        // word, not the longer परिच्छेद the scene used to carry.
        val realWord = Regex("name=\"passages\">([^<]*)<").find(real)?.groupValues?.get(1)
        val demoWord = Regex("name=\"demo_passages_manager_title\">([^<]*)<").find(hi)?.groupValues?.get(1)
        assertEquals("the Hindi demo title must be the real screen title", realWord, demoWord)
        assertFalse(
            "the Hindi title must not be the old परिच्छेद",
            demoWord == "\u092a\u0930\u093f\u091a\u094d\u091b\u0947\u0926"
        )
    }

    @Test
    fun theLibraryTopBarAndCardFollowTheRealScreen() {
        val scene = source("PassagesManagerDemo.kt")
        val library = scene.substringAfter("private fun LibraryFrame(")
        // The real Library bar's overflow, not a Search action.
        assertTrue(
            "the Library bar must draw the MoreVert overflow",
            library.contains("Icons.Default.MoreVert")
        )
        assertTrue(
            "the overflow must name itself with the real string",
            library.contains("R.string.library_more_actions")
        )
        val topBar = library.substringAfter("// Top app bar").substringBefore("HorizontalDivider()")
        assertFalse(
            "the Library bar must not draw a Search action",
            topBar.contains("Icons.Default.Search")
        )
        assertFalse(
            "the Library bar must not name a Search action",
            topBar.contains("R.string.search")
        )
        // The Library home carries the new-paper FAB.
        assertTrue(
            "the Library home must draw the new-paper FAB",
            library.contains("FloatingActionButton(")
        )
        assertTrue(
            "the FAB must name itself with the real new-paper string",
            library.contains("R.string.new_paper")
        )
        // The paper card draws the real summary, the two category actions and
        // Study alone on its own full-width row.
        assertTrue(
            "the paper card must use the real question-count plural",
            scene.contains("R.plurals.r2_lib_questions_count")
        )
        assertTrue(
            "the paper card must use the real minutes label",
            scene.contains("R.string.r2_lib_minutes")
        )
        assertTrue(
            "the paper card must use the real negative-marking label",
            scene.contains("R.string.r2_lib_negative")
        )
        assertTrue(
            "the paper card must draw a full-width Study button",
            scene.contains("R.string.study")
        )
        assertTrue(
            "the paper card must draw the two category actions",
            scene.contains("R.string.show_categories") &&
                scene.contains("R.string.manage")
        )
        // The drawer subset is stated in the copy rather than hidden.
        val en = File("src/main/res/values/strings_demo_passages_manager.xml").readText()
        assertTrue(
            "the copy must say the menu holds more than the scene shows",
            en.contains("more destinations than this scene shows")
        )
    }

    @Test
    fun thePassagesScreenAndEditorUseTheRealControls() {
        val scene = source("PassagesManagerDemo.kt")
        // The scope trigger is the shared filled Button, not a drawn pill.
        assertTrue(
            "the scope trigger must be a real Button",
            scene.contains("Button(")
        )
        assertFalse(
            "the scope trigger must not be a hand-drawn pill",
            scene.contains("contentColor = MaterialTheme.colorScheme.onPrimary")
        )
        // The passage card's actions are the real 48 dp control size.
        val card = scene.substringAfter("private fun PassageCard(")
        assertFalse(
            "the passage card actions must not be 32 dp boxes",
            card.contains(".size(32.dp)")
        )
        // The member row's unassign action names itself.
        assertTrue(
            "the unassign action must name itself with the real string",
            scene.contains("R.string.passage_unassign_member")
        )
        assertFalse(
            "the unassign icon must not be unnamed",
            scene.contains("Icons.Default.LinkOff,\n            contentDescription = null")
        )
        // The editor draws the real category picker, the picture row, the block
        // editor and the live preview.
        assertTrue(
            "the editor's category field must be an exposed dropdown",
            scene.contains("ExposedDropdownMenuBox(")
        )
        assertTrue(
            "the category picker must read the real empty-state string",
            scene.contains("R.string.select_category")
        )
        assertTrue(
            "the editor must offer the real picture picker",
            scene.contains("R.string.pick")
        )
        assertTrue(
            "the editor must draw a live preview",
            scene.contains("R.string.preview")
        )
        assertFalse(
            "the editor must not be a single hint box",
            scene.contains("demo_passages_manager_editor_hint")
        )
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_passages_manager.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_passages_manager_hi.xml")
        assertEquals("en/hi demo_passages_manager key sets must match", en, hi)
        assertTrue("expected demo_passages_manager title", en.contains("demo_passages_manager_title"))
        assertTrue("expected demo_passages_manager body", en.contains("demo_passages_manager_body"))
        assertTrue(
            "expected demo_passages_manager description",
            en.contains("demo_passages_manager_demo_description")
        )
        assertTrue(
            "expected demo_passages_manager sample passage title",
            en.contains("demo_passages_manager_passage_title")
        )
        assertTrue(
            "expected demo_passages_manager member question",
            en.contains("demo_passages_manager_member_one")
        )
    }
}
