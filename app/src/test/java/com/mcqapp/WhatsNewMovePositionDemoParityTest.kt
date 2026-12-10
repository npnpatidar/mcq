package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new move-to-position / passage-header-reorder demo.
 *
 * The scene redraws Browse's move-to-position dialog and a passage header with
 * its own composables, and nothing structural pins that redraw to what actually
 * ships. These read the source and string resources instead and anchor on
 * stable markers: the real move-to-position / passage-reorder strings Browse
 * uses and the string keys the demo defines.
 */
class WhatsNewMovePositionDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> {
        val keyRegex = Regex("""<string\s+name="([^"]+)"""")
        return File(path).readLines().mapNotNull { keyRegex.find(it)?.groupValues?.get(1) }.toSet()
    }

    @Test
    fun theSceneUsesTheRealMoveToPositionAndPassageReorderStrings() {
        val scene = source("MovePositionDemo.kt")
        // The row action and dialog come from the real Browse strings, not
        // demo-local literals, so the scene stays faithful.
        assertTrue(scene.contains("R.string.browse_move_to_position_title"))
        assertTrue(scene.contains("R.string.browse_position_reachable_range"))
        assertTrue(scene.contains("R.string.browse_move_to_position"))
        assertTrue(scene.contains("R.string.apply"))
        assertTrue(scene.contains("R.string.cancel"))
        // The passage header shows the real reorder affordances for context.
        assertTrue(scene.contains("R.string.move_passage_up"))
        assertTrue(scene.contains("R.string.move_passage_down"))
        assertTrue(scene.contains("Icons.Default.KeyboardArrowDown"))
        assertTrue(scene.contains("Icons.Default.KeyboardArrowUp"))
        // The finger must target the move action and the confirm button.
        assertTrue(scene.contains("demoTarget(targets, TARGET_MOVE_TO_POSITION)"))
        assertTrue(scene.contains("demoTarget(targets, TARGET_CONFIRM_MOVE)"))
        // The dialog step must be present.
        assertTrue(scene.contains("showDialog"))
    }

    @Test
    fun theTopBarIsBrowsesNormalModeBar() {
        val scene = source("MovePositionDemo.kt")
        val bar = scene.substringAfter("private fun BrowseTopBar(")
        // Browse's normal (non-selection) bar: Add, Duplicates (CopyAll) and
        // Select (Checklist), each named for TalkBack. MoreVert belongs to
        // selection mode and must not appear here.
        assertTrue(bar.contains("Icons.Default.Add"))
        assertTrue(bar.contains("Icons.Default.CopyAll"))
        assertTrue(bar.contains("Icons.Default.Checklist"))
        assertFalse(
            "the normal bar must not carry the selection-mode overflow icon",
            bar.contains("Icons.Default.MoreVert")
        )
        assertFalse(
            "the scene must not import the overflow icon",
            scene.contains("import androidx.compose.material.icons.filled.MoreVert")
        )
        val add = bar.indexOf("Icons.Default.Add")
        val duplicates = bar.indexOf("Icons.Default.CopyAll")
        val select = bar.indexOf("Icons.Default.Checklist")
        assertTrue("Add precedes Duplicates", add in 0 until duplicates)
        assertTrue("Duplicates precedes Select", duplicates in 0 until select)
        // Add names itself for TalkBack.
        assertTrue(
            "the Add icon must name itself",
            bar.contains("contentDescription = stringResource(R.string.add_question)")
        )
        // The title is the paper's own, not the generic Browse string.
        assertFalse(
            "the bar must not title itself with the generic Browse string",
            scene.contains("stringResource(R.string.browse)")
        )
        assertTrue(
            "the bar must show the paper's own title",
            bar.contains("R.string.demo_move_position_paper_title")
        )
    }

    @Test
    fun theRowIndexAndSearchFieldFollowTheRealScreen() {
        val scene = source("MovePositionDemo.kt")
        // The row index is Browse's own "1." format, not a bare number.
        assertTrue(
            "the row index must use Browse's editor_index format",
            scene.contains("stringResource(R.string.editor_index, position)")
        )
        assertFalse(
            "the row index must not be a bare number",
            scene.contains("position.toString()")
        )
        // Browse's search field carries no leading icon.
        assertFalse(
            "the search field must not draw a leading Search icon",
            scene.contains("Icons.Default.Search")
        )
        assertFalse(
            "the scene must not declare a leadingIcon slot",
            scene.contains("leadingIcon")
        )
        // The passage header draws its body preview too.
        assertTrue(
            "the passage header must draw its body preview",
            scene.contains("R.string.demo_move_position_passage_body")
        )
        // No focusable control that does nothing: the finger is theatre, so
        // every row and header action is a stand-in.
        assertFalse(
            "the scene must not draw no-op IconButtons",
            Regex("IconButton\\(onClick = \\{\\}").containsMatchIn(scene)
        )
        assertTrue(
            "the row actions must be stand-in boxes named for TalkBack",
            scene.contains("DrawnRowAction(")
        )
    }

    @Test
    fun theSceneDefinesTheDemoEntryPoint() {
        val scene = source("MovePositionDemo.kt")
        assertTrue(scene.contains("internal fun MovePositionDemo(active: Boolean, modifier: Modifier = Modifier)"))
        assertTrue(scene.contains("DemoLoop("))
    }

    @Test
    fun thePositionFieldOpensPrefilledAndApplyConfirmsTheLanding() {
        val scene = source("MovePositionDemo.kt")
        val script = scene.substringAfter("script = {")
        // Real Browse pre-fills the dialog with the question's current
        // 1-based position (BrowseScreen's move-to-position handler), so the
        // dialog opens showing "3" for this last row — never empty — and the
        // script then replaces it with "1".
        assertFalse(
            "the dialog must never open with an empty position field",
            scene.contains("positionText = \"\"")
        )
        val openAt = script.indexOf("showDialog = true")
        val prefillAt = script.indexOf("positionText = \"3\"", openAt)
        val replaceAt = script.indexOf("positionText = \"1\"")
        assertTrue(
            "the dialog must open pre-filled with the current position",
            openAt >= 0 && prefillAt > openAt && replaceAt > prefillAt
        )
        // Apply confirms the actual landing position with the real string
        // (requests clamp to the reachable range), shown after the reorder.
        assertTrue(
            "Apply must confirm the landing position with Browse's own string",
            scene.contains("R.string.browse_moved_to_position, 1")
        )
        val movedAt = script.indexOf("showMoved = true")
        assertTrue(
            "the moved confirmation must follow the reorder",
            movedAt > script.indexOf("rows = MOVED_ORDER")
        )
    }

    @Test
    fun theRunEdgesDisableOutwardArrowsAndLaterMembersAreLabelled() {
        val scene = source("MovePositionDemo.kt")
        // A passage member at its run edge cannot move outwards: the first
        // member's up arrow and the last member's down arrow are drawn
        // disabled, through the shared row action's enabled state.
        assertTrue(
            "edge members must disable their outward arrow",
            scene.contains("canMoveUp = index > 0") &&
                scene.contains("canMoveDown = index < rows.lastIndex") &&
                scene.contains("enabled = canMoveUp") &&
                scene.contains("enabled = canMoveDown")
        )
        val shared = source("BrowseSearchDemo.kt")
        assertTrue(
            "the shared row action must grey a disabled arrow",
            shared.contains("enabled: Boolean = true") &&
                shared.contains("onSurfaceVariant.copy(alpha = 0.38f)")
        )
        // Later members carry the real In-passage label; only the first
        // member sits under the header.
        assertTrue(
            "later members must carry the in-passage label",
            scene.contains("R.string.in_passage_label") &&
                scene.contains("if (index > 0)")
        )
        // The header body is uncapped, at the title row's own inset.
        val header = scene.substringAfter("private fun PassageHeader()")
            .substringBefore("private fun PassageHeaderAction(")
        assertFalse(
            "the passage body must not be capped at two lines",
            header.contains("maxLines = 2")
        )
    }

    @Test
    fun theBulkTogglesAndScrollingFollowRealBrowse() {
        val scene = source("MovePositionDemo.kt")
        // The bulk action sits above the sticky search row, whose field
        // carries the filter toggle beside it.
        assertTrue(
            "the bulk action must sit above the search row",
            scene.indexOf("MatchInBulkBookmarkActions(") <
                scene.indexOf("BrowseSearchField()")
        )
        assertTrue(
            "the search row must draw the filter toggle",
            scene.contains("R.string.r2_browse_show_filters")
        )
        // The passage group sits in the list's scroll viewport, and the
        // script scrolls to the move action before tapping it.
        assertTrue(
            "the scene must own a DemoScroll for its list region",
            scene.contains("val scroll = remember { DemoScroll() }") &&
                scene.contains(".viewport(scroll)")
        )
        val script = scene.substringAfter("script = {")
        val scrollAt = script.indexOf("scroll.scrollToTarget(targets, TARGET_MOVE_TO_POSITION)")
        assertTrue(
            "the script must scroll to the move action before tapping it",
            scrollAt >= 0 &&
                script.indexOf("targets.center(TARGET_MOVE_TO_POSITION)", scrollAt) > scrollAt
        )
    }

    @Test
    fun englishAndHindiStringKeysMatchOneToOne() {
        val en = stringKeys("src/main/res/values/strings_demo_move_position.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_move_position_hi.xml")
        val expected = setOf(
            "demo_move_position_title",
            "demo_move_position_body",
            "demo_move_position_demo_description",
            "demo_move_position_paper_title",
            "demo_move_position_passage_title",
            "demo_move_position_passage_body",
            "demo_move_position_q1",
            "demo_move_position_q2",
            "demo_move_position_q3"
        )
        assertEquals(expected, en)
        assertEquals(expected, hi)
    }
}
