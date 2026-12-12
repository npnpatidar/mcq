package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the hidden-cards what's-new demo scene.
 *
 * The scene redraws Study's card-actions menu, the hidden-cards dialog and its
 * delete confirmation out of its own composables. These read the source and
 * pin the claims the r01 review made: the row actions and status icons, the
 * menu order, the dialog's own caps, Study's option rows (marks, never
 * letters), the header that shows no scope line for a whole paper, and the
 * clock line that carries the band. The en/hi demo keys are pinned one-for-one.
 */
class WhatsNewHiddenCardsDemoParityTest {

    private fun scene(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/HiddenCardsDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneCarriesTheDialogsRowActionsAndStatusMarks() {
        val scene = scene()
        // Restore and delete: the two actions a hidden row has.
        assertTrue(scene.contains("R.string.suspend_dialog_unsuspend"))
        assertTrue(scene.contains("R.string.suspend_row_delete"))
        // Suspended keeps the slashed eye, buried keeps the clock.
        assertTrue(scene.contains("Icons.Filled.VisibilityOff"))
        assertTrue(scene.contains("Icons.Filled.Schedule"))
        assertTrue(scene.contains("R.string.suspend_status_suspended"))
        assertTrue(scene.contains("R.string.suspend_status_buried"))
    }

    @Test
    fun theMenuKeepsTheRealOrder() {
        val scene = scene()
        val scope = scene.indexOf("R.string.of_study_scope")
        val bury = scene.indexOf("R.string.suspend_action_bury")
        val suspend = scene.indexOf("R.string.suspend_action_suspend")
        val openList = scene.indexOf("R.string.suspend_action_open_list")
        // The real Study overflow order (StudyScreen.kt:1180-1210).
        assertTrue(
            "the card-actions menu must keep Study's order",
            scope in 0 until bury && bury in 0 until suspend && suspend in 0 until openList
        )
    }

    @Test
    fun theDialogKeepsItsOwnCapsAndCopy() {
        val scene = scene()
        // Title, Close, the delete title and its confirmation copy.
        assertTrue(scene.contains("R.string.suspend_dialog_title"))
        assertTrue(scene.contains("R.string.close"))
        assertTrue(scene.contains("R.string.delete_question_title"))
        assertTrue(scene.contains("R.string.delete_question_confirm"))
        // The list cap and the quoted-name cap match SuspendedCardsDialog.kt.
        assertTrue("the list must cap at the dialog's 280 dp", scene.contains("heightIn(max = 280.dp)"))
        assertTrue("the row text must allow the dialog's three lines", scene.contains("maxLines = 3"))
        assertTrue("the quoted name must cap at the dialog's 80 characters", scene.contains("length > 80"))
    }

    @Test
    fun theCardDrawsStudysOptionRowsNotLetters() {
        val scene = scene()
        // One shared mark vocabulary in the shared 32 dp slot: square for the
        // multi-correct question, circle for the single-correct one.
        assertTrue(
            "the option row must use Study's shared OptionMark",
            scene.contains("OptionMark(")
        )
        assertTrue(scene.contains("\"▢\""))
        assertTrue(scene.contains("\"○\""))
        // No letters ever print on a Study option row.
        assertFalse("a Study option row never prints a letter", scene.contains("option.key +"))
        // bodyLarge option text and the 48 dp row, like StudyScreen.kt:1487-1516.
        assertTrue(scene.contains("heightIn(min = 48.dp)"))
        assertTrue(scene.contains("MaterialTheme.typography.bodyLarge"))
    }

    @Test
    fun theHeaderShowsNoScopeLineForAWholePaper() {
        val scene = scene()
        // A whole-paper sitting shows the paper title alone; there is no second
        // line, so the scene must not draw one.
        assertTrue(scene.contains("R.string.demo_hidden_cards_paper_title"))
        assertFalse(
            "the whole-paper header must not draw a scope line",
            scene.contains("R.string.demo_hidden_cards_scope_whole_paper")
        )
    }

    @Test
    fun theClockCarriesTheVerbAndTheBand() {
        val scene = scene()
        // The real second clock line is the verb and the band together.
        assertTrue(scene.contains("R.string.r2_study_clock_state"))
        assertTrue(scene.contains("clockBandColors()"))
        // The band comes from the real rule, not a hardcoded label.
        assertTrue(scene.contains("Study.dwellBand("))
        assertTrue(scene.contains("studyDwellBandRes("))
        // At 0 s the clock is neutral, so it wears onSurface, not primary.
        assertTrue(scene.contains("Study.DwellBand.NEUTRAL -> MaterialTheme.colorScheme.onSurface"))
        // The time is formatted by the real clock formatter.
        assertTrue(scene.contains("Dwell.format("))
        assertFalse("the clock time must not be a literal", scene.contains("\"0:00\""))
    }

    @Test
    fun theSceneKeepsTheKitUsage() {
        val scene = scene()
        assertTrue(scene.contains("DemoLoop("))
        assertTrue(scene.contains("modifier.fillMaxSize().demoRoot(targets)"))
        assertTrue(scene.contains("finger.Draw()"))
        assertTrue(scene.contains("finger.hide()"))
        // One honest final frame: the delete confirmation is visible.
        assertTrue(scene.contains("confirmDeleteOpen = true"))
    }

    /**
     * The Study card always carries the fixed Simplified footer below it
     * (inert Guess row + Check), the question body and the dialog list are
     * DemoScroll viewports, the dialog title wears the AlertDialog headline
     * style, and the clock's second line is labelMedium like the real one.
     * The script scrolls each dialog row into view before tapping it.
     */
    @Test
    fun theCardCarriesTheFixedFooterAndBothRegionsScroll() {
        val scene = scene()
        // The footer the real Simplified mode draws below the card.
        assertTrue(scene.contains("Icons.Filled.Casino"))
        assertTrue(scene.contains("R.string.guessing"))
        assertTrue(scene.contains("R.string.guessing_this_is_a_guess"))
        assertTrue(scene.contains("R.string.check"))
        val cardOptions = scene.indexOf("DemoOptionRow(option,")
        val footerCheck = scene.indexOf("R.string.check")
        assertTrue(
            "the Check footer must sit below the question card",
            cardOptions >= 0 && footerCheck > cardOptions
        )
        // Both scrolling regions go through the kit, bounded as the real
        // screen bounds them; no inline scroll remains.
        assertTrue(scene.contains("val cardScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains("val dialogScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains(".viewport(cardScroll)"))
        assertTrue(scene.contains(".viewport(dialogScroll)"))
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
        // The script scrolls each tapped dialog row into view first.
        val restoreScroll = scene.indexOf("scrollToTarget(targets, TARGET_RESTORE_QUESTION)")
        val restoreTap = scene.indexOf("targets.center(TARGET_RESTORE_QUESTION)", restoreScroll)
        assertTrue(
            "the script must scroll to the restore row before re-reading it",
            restoreScroll >= 0 && restoreTap > restoreScroll
        )
        val deleteScroll = scene.indexOf("scrollToTarget(targets, TARGET_DELETE_FLASHCARD)")
        val deleteTap = scene.indexOf("targets.center(TARGET_DELETE_FLASHCARD)", deleteScroll)
        assertTrue(
            "the script must scroll to the delete row before re-reading it",
            deleteScroll >= 0 && deleteTap > deleteScroll
        )
        // The dialog title wears the real AlertDialog title style.
        val title = scene.substringAfter("R.string.suspend_dialog_title").take(240)
        assertTrue(
            "the dialog title must wear headlineSmall",
            title.contains("MaterialTheme.typography.headlineSmall")
        )
        // The clock's second line is labelMedium, like the real header.
        val clockLine = scene.substringAfter("R.string.r2_study_clock_state").take(300)
        assertTrue(
            "the clock second line must wear labelMedium",
            clockLine.contains("MaterialTheme.typography.labelMedium")
        )
    }

    @Test
    fun theDemoStringsArePairedOneForOne() {
        val en = stringNames("src/main/res/values/strings_demo_hidden_cards.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_hidden_cards_hi.xml")
        val expected = setOf(
            "demo_hidden_cards_title",
            "demo_hidden_cards_body",
            "demo_hidden_cards_demo_description",
            "demo_hidden_cards_card_question",
            "demo_hidden_cards_card_flashcard",
            "demo_hidden_cards_card_vessels",
            "demo_hidden_cards_paper_title",
            "demo_hidden_cards_option_a",
            "demo_hidden_cards_option_b",
            "demo_hidden_cards_option_c",
            "demo_hidden_cards_option_d",
            "demo_hidden_cards_vessels_a",
            "demo_hidden_cards_vessels_b",
            "demo_hidden_cards_vessels_c",
            "demo_hidden_cards_vessels_d"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
        assertFalse("the dead scope string must be gone", en.contains("demo_hidden_cards_scope_whole_paper"))
    }
}