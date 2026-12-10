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
        // The drawer now draws all nine destinations in the real order, so
        // the old subset acknowledgement in the copy is gone.
        val en = File("src/main/res/values/strings_demo_passages_manager.xml").readText()
        assertFalse(
            "the copy must not claim the menu holds more than the scene shows",
            en.contains("more destinations than this scene shows")
        )
        val drawerOrder = listOf(
            "history", "sessions", "stats", "bookmarks", "tags_screen_title",
            "search", "passages", "settings", "ai_schemas"
        ).map { scene.indexOf("stringResource(R.string.$it)") }
        assertTrue(
            "all nine drawer destinations must appear in the real order",
            drawerOrder.all { it >= 0 } &&
                drawerOrder.zipWithNext().all { (a, b) -> a < b }
        )
        // Zero minutes / zero negative marking are omitted from the summary,
        // never drawn as zero segments.
        assertTrue(
            "the summary must omit zero minutes and zero negative segments",
            scene.contains("if (minutes > 0)") && scene.contains("if (negative > 0)")
        )
        assertFalse(
            "no scene card may carry a zero negative segment",
            scene.contains("negative = \"0\"")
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
        // The picker is seeded with the first category and has no trailing
        // icon: it reads that category's title, never the placeholder.
        val picker = scene.substringAfter("private fun CategoryPickerField()")
            .substringBefore("private fun NewPassageEditorFrame")
        assertTrue(
            "the category picker must read the seeded first category",
            picker.contains("R.string.demo_passages_manager_editor_category")
        )
        assertFalse(
            "the category picker must not read the select-category placeholder",
            picker.contains("R.string.select_category")
        )
        assertFalse(
            "the category picker must not draw a trailing icon",
            picker.contains("TrailingIcon")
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
        // A new form opens empty: the passage-image label and wrap-content
        // Pick above the block editor, the Add-block control, no invented
        // block rows, and a preview rendering the form's (empty) elements.
        val editor = scene.substringAfter("private fun NewPassageEditorFrame")
        assertTrue(
            "the editor must draw the passage-image label above Pick",
            editor.contains("R.string.passage_image") &&
                editor.indexOf("R.string.passage_image") < editor.indexOf("R.string.pick")
        )
        assertTrue(
            "the editor must offer the real Add-block control",
            editor.contains("R.string.add_block")
        )
        assertFalse(
            "the editor must not invent labelled block rows",
            scene.contains("demo_passages_manager_block_hint")
        )
        assertFalse(
            "the empty form's preview must not show sample passage text",
            editor.contains("demo_passages_manager_passage_preview")
        )
    }

    @Test
    fun theDrawerListAndEditorScrollInViewports() {
        val scene = source("PassagesManagerDemo.kt")
        // The drawer list, the passages list and the editor body are each
        // scrolling viewports under fixed chrome; the script scrolls to the
        // Passages drawer row and to Show-questions before tapping them.
        assertTrue(
            "the scene must own DemoScrolls for its scrolling regions",
            scene.contains("val drawerScroll = remember { DemoScroll() }") &&
                scene.contains("val listScroll = remember { DemoScroll() }")
        )
        assertTrue(
            "at least the drawer, list and editor bodies must scroll in viewports",
            scene.split(".viewport(").size - 1 >= 3
        )
        val script = scene.substringAfter("script = {")
        val drawerAt = script.indexOf("drawerScroll.scrollToTarget(targets, TARGET_PASSAGES_DRAWER)")
        val showAt = script.indexOf("listScroll.scrollToTarget(targets, TARGET_SHOW_QUESTIONS)")
        assertTrue(
            "the script must scroll to the Passages row before tapping it",
            drawerAt >= 0 &&
                script.indexOf("targets.center(TARGET_PASSAGES_DRAWER)", drawerAt) > drawerAt
        )
        assertTrue(
            "the script must scroll to Show-questions before tapping it",
            showAt > drawerAt &&
                script.indexOf("targets.center(TARGET_SHOW_QUESTIONS)", showAt) > showAt
        )
    }

    @Test
    fun theAddBlockUsesTheRealEditorString() {
        // The real Add-block control (BlockListEditor) reads add_block, and
        // this scene now draws that real string directly, so the wording
        // matches by construction and no demo mirror remains in either locale.
        val scene = source("PassagesManagerDemo.kt")
        val editor = scene.substringAfter("private fun NewPassageEditorFrame")
        assertTrue(
            "the editor must draw the real add_block string",
            editor.contains("R.string.add_block")
        )
        assertFalse(
            "the editor must not draw a demo add-block mirror",
            editor.contains("demo_passages_manager_add_block")
        )
        val en = File("src/main/res/values/strings_demo_passages_manager.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_passages_manager_hi.xml").readText()
        assertFalse(
            "no EN demo add-block mirror may remain",
            en.contains("demo_passages_manager_add_block")
        )
        assertFalse(
            "no HI demo add-block mirror may remain",
            hi.contains("demo_passages_manager_add_block")
        )
        assertFalse(
            "the invented block hint string must not come back",
            en.contains("demo_passages_manager_block_hint")
        )
    }

    @Test
    fun theLibraryFrameKeepsTheRealListPaddingAndTitleRowActions() {
        val scene = source("PassagesManagerDemo.kt")
        // CR-2: the Library frame's list carries the real LazyColumn's
        // content padding (16dp sides, 8dp top, 88dp bottom for the FAB).
        val library = scene.substringAfter("private fun LibraryFrame(")
            .substringBefore("private fun LibraryPaperCard(")
        assertTrue(
            "the Library list must keep the real content padding",
            library.contains("start = 16.dp") &&
                library.contains("end = 16.dp") &&
                library.contains("top = 8.dp") &&
                library.contains("bottom = 88.dp")
        )
        assertFalse(
            "the Library list must not keep the old 10dp padding",
            library.contains(".padding(10.dp)")
        )
        // The paper card's Show/Tune actions sit at the right of the title
        // row (LibraryPaperCard), not in a row below the summary.
        val card = scene.substringAfter("private fun LibraryPaperCard(")
            .substringBefore("/** One row in the Library drawer menu. */")
        assertTrue(
            "the title and summary must sit in a weighted column",
            card.contains("Column(modifier = Modifier.weight(1f))")
        )
        val showIndex = card.indexOf("Icons.Default.Visibility")
        assertTrue(
            "the category actions must sit in the title row, before Study",
            showIndex > card.indexOf("Modifier.weight(1f)") &&
                card.indexOf("Icons.Default.Tune") > showIndex &&
                showIndex < card.indexOf("R.string.study")
        )
        assertFalse(
            "the actions must not return to a row below the summary",
            card.contains("Arrangement.spacedBy(2.dp)")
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
