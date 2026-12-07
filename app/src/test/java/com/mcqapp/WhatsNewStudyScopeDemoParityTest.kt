package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the study-scope what's-new demo.
 *
 * The scene redraws the Study scope picker out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and anchor on the stable string names the real picker uses, plus the
 * en/hi key parity for the demo's own strings.
 */
class WhatsNewStudyScopeDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealScopePickerLabels() {
        val scene = source("StudyScopeDemo.kt")
        // The menu entry and dialog title come from the real Study scope picker.
        assertTrue(
            "the scene must use the real Study scope label",
            scene.contains("R.string.of_study_scope")
        )
        // The three scope choices the feature promises.
        assertTrue(
            "the scene must show the Wrong answers scope",
            scene.contains("R.string.of_scope_mistakes")
        )
        assertTrue(
            "the scene must show the By tag scope",
            scene.contains("R.string.of_scope_tag_choice")
        )
        assertTrue(
            "the scene must show the Bookmarked scope",
            scene.contains("R.string.of_scope_bookmarks")
        )
        // The real start action.
        assertTrue(
            "the scene must use the real Start studying action",
            scene.contains("R.string.of_scope_start")
        )
        // Tag picking uses the real picker copy.
        assertTrue(
            "the scene must use the real tag-pick label",
            scene.contains("R.string.of_scope_pick_tag")
        )
    }

    @Test
    fun theSceneTargetsTheMenuOptionAndStart() {
        val scene = source("StudyScopeDemo.kt")
        assertTrue("menu must be a demo target", scene.contains("demoTarget(targets, TARGET_MENU)"))
        assertTrue("by-tag option must be a demo target", scene.contains("demoTarget(targets, TARGET_BY_TAG)"))
        assertTrue("start must be a demo target", scene.contains("demoTarget(targets, TARGET_START)"))
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    @Test
    fun theCardDrawsStudysOptionRowsAndFooterButton() {
        val scene = source("StudyScopeDemo.kt")
        // Study's marks in the shared 32 dp slot, never letters.
        assertTrue("option rows must use Study's shared OptionMark", scene.contains("OptionMark("))
        assertTrue(scene.contains("\"▢\""))
        assertFalse("a Study option row never prints a letter", scene.contains("label = \"A\""))
        // bodyLarge text and the 48 dp row with an 8 dp rounded background.
        assertTrue(scene.contains("heightIn(min = 48.dp)"))
        assertTrue(scene.contains("MaterialTheme.typography.bodyLarge"))
        assertTrue(scene.contains("RoundedCornerShape(8.dp)"))
        // The unanswered MCQ footer is a filled Check, not an outlined Show answer.
        assertTrue("the card action must be the real Check button", scene.contains("R.string.check"))
        assertFalse(
            "an unanswered MCQ card must not offer Show answer",
            scene.contains("R.string.show_answer")
        )
    }

    @Test
    fun theStatsRowCarriesTheClockStateLine() {
        val scene = source("StudyScopeDemo.kt")
        // Study always renders the second clock line (verb · band).
        assertTrue(scene.contains("R.string.r2_study_clock_state"))
        assertTrue("the band must come from the real rule", scene.contains("Study.dwellBand("))
        assertTrue("the reading must come from the real formatter", scene.contains("Dwell.format("))
        assertFalse("the clock time must not be a literal", scene.contains("\"0:18\""))
    }

    @Test
    fun theStartButtonFollowsTheRealRule() {
        val scene = source("StudyScopeDemo.kt")
        // A by-tag sitting is not actionable until a tag is picked, so Start
        // disables itself with the picker's own rule.
        assertTrue("Start must use the picker's own rule", scene.contains("canStartScope("))
        assertTrue(scene.contains("ScopeChoice.TAG"))
        // The overflow menu is a stand-in for the real DropdownMenu; the scene
        // says so rather than pretending otherwise.
        assertTrue(
            "the scene must record that the real menu is a DropdownMenu",
            scene.contains("DropdownMenu")
        )
    }

    @Test
    fun theStartTapOpensTheFreshSitting() {
        val scene = source("StudyScopeDemo.kt")
        // The real confirm stops this sitting and pushes a new study route
        // for the tag (StudyScreen.kt, onPickTag). The scene must answer the
        // tap with the same visible effect: the picker closes and the Study
        // screen shows a fresh sitting.
        assertTrue(scene.contains("tagScopeStarted = true"))
        assertTrue("the Start tap must close the picker", scene.contains("dialogOpen = false"))
        assertTrue(
            "the fresh sitting must flow into the stats row",
            scene.contains("StudyStatsRow(freshSitting = tagScopeStarted)")
        )
        // The fresh numbers: nothing reviewed and no time on the clock, and
        // the clock reading follows the fresh flag instead of a literal.
        assertTrue(scene.contains("val reviewed = if (freshSitting) 0 else 3"))
        assertTrue(scene.contains("Dwell.format(clockSeconds)"))
        assertFalse(scene.contains("Dwell.format(18L)"))
        // The new frame must stay long enough to read, in the scenes' band.
        val hold = Regex("""tagScopeStarted = true\s*\n\s*delay\((\d+)\)""")
            .find(scene)?.groupValues?.get(1)?.toInt()
        assertTrue("the fresh sitting must be held for reading (was $hold)", hold in 900..2000)
    }

    /**
     * The Start tap opens a by-tag sitting, and a by-tag sitting prints the
     * scope label under its title — the Study header's own `of_scope_tag` copy
     * (StudyViewModel.kt resolves it from the scope, StudyScreen.kt prints it)
     * with the tag the picker picked. The label follows the same flag as the
     * fresh tally, so it appears with the new sitting and not before it.
     */
    @Test
    fun theFreshSittingDrawsTheRealScopeLabel() {
        val scene = source("StudyScopeDemo.kt")
        assertTrue(
            "the label must be the Study header's own by-tag copy",
            scene.contains("R.string.of_scope_tag")
        )
        // The label reads "By tag: <name>": one argument, the tag the picker
        // picked, resolved through the real by-tag copy.
        val labelCall = Regex(
            """stringResource\(\s*R\.string\.of_scope_tag,\s*""" +
                """stringResource\(R\.string\.demo_study_scope_tag_name\)\s*\)"""
        )
        assertTrue(
            "the label must carry the tag the picker picked",
            labelCall.containsMatchIn(scene)
        )
        // The label lives in the top bar's own fresh-sitting branch, so it
        // appears with the new sitting and not somewhere else in the scene.
        val bar = scene.substringAfter("private fun StudyTopBar(")
        assertTrue(
            "the label must ride the top bar's fresh-sitting branch",
            bar.contains("if (freshSitting)") && bar.contains("R.string.of_scope_tag")
        )
        // The label is the same second line the real header draws, in style.
        assertTrue(
            "the label must wear the header's second-line style",
            scene.contains("MaterialTheme.typography.labelSmall")
        )
        // The whole-paper sitting prints no label, exactly as the real header
        // does not (StudyScreen.kt:1126).
        assertTrue(
            "the top bar must take the fresh-sitting flag",
            scene.contains("StudyTopBar(targets = targets, freshSitting = tagScopeStarted)")
        )
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_study_scope.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_study_scope_hi.xml")
        assertEquals("en/hi demo_study_scope key sets must match", en, hi)
        assertTrue("expected demo_study_scope keys", en.contains("demo_study_scope_title"))
        assertTrue("expected demo_study_scope body", en.contains("demo_study_scope_body"))
        assertTrue(
            "expected demo_study_scope description",
            en.contains("demo_study_scope_demo_description")
        )
    }
}
