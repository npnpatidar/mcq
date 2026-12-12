package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the study-bookmark what's-new demo scene.
 *
 * The scene redraws Study's bookmark toggle out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on stable strings: the resource name the real
 * Study header uses and the icon names it draws with. The string files are
 * also checked for one-for-one en/hi key parity so the demo never ships a
 * missing translation.
 */
class WhatsNewStudyBookmarkDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/StudyBookmarkDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheStudyBookmarkIconsAndCopy() {
        val scene = source()
        // The toggle flips between outline and filled, the same glyphs
        // StudyScreen draws for the bookmark button.
        assertTrue(
            "the unbookmarked state must use the Study outline icon",
            scene.contains("Icons.Default.BookmarkBorder")
        )
        assertTrue(
            "the bookmarked state must use the Study filled icon",
            Regex("""Icons\.Default\.Bookmark(?!Border)""").containsMatchIn(scene)
        )
        // Study names the toggle with bookmark_question (the same label it
        // uses for the button's content description).
        assertTrue(
            "the toggle must use Study's bookmark_question copy",
            scene.contains("R.string.bookmark_question")
        )
    }

    @Test
    fun theSceneEndsOnTheBookmarkedState() {
        val scene = source()
        // The final frame is the explanatory frame: it must leave the
        // question bookmarked with the finger hidden.
        assertTrue(
            "final frame must show the bookmarked state",
            scene.contains("bookmarked = true")
        )
        assertTrue(
            "final frame must hide the finger",
            scene.contains("finger.hide()")
        )
    }

    @Test
    fun theCardDrawsStudysOptionRows() {
        val scene = source()
        // Study's shared mark in its 32 dp slot, then bodyLarge option text,
        // over the same 48 dp minimum height (StudyScreen.kt:1505-1536).
        assertTrue("option rows must use Study's shared OptionMark", scene.contains("OptionMark("))
        assertTrue(scene.contains("\"▢\""))
        assertTrue(scene.contains("MaterialTheme.typography.bodyLarge"))
        assertTrue(scene.contains("heightIn(min = 48.dp)"))
        assertFalse(
            "the option text must not use bodyMedium like a list row",
            scene.contains("MaterialTheme.typography.bodyMedium")
        )
    }

    @Test
    fun theClockReadsFromTheRealFormatter() {
        val scene = source()
        assertTrue("the clock must be formatted by Dwell.format", scene.contains("Dwell.format("))
        assertFalse("the clock reading must not be a literal", scene.contains("\"0:00\""))
    }

    @Test
    fun theStandInControlsSayWhyTheyAreStandIns() {
        val scene = source()
        // Both header controls are pictures of the real ones; the scene says so
        // rather than implying they fire.
        assertTrue(scene.contains("Box("))
        assertTrue(scene.contains("non-focusable"))
        assertTrue(scene.contains("IconButton"))
    }

    /**
     * The footer drawn is Classic mode's Show answer, and the scene states
     * Classic mode in its KDoc rather than implying the default Simplified
     * footer. The question-card body is a DemoScroll viewport, the region
     * that scrolls on the real screen.
     */
    @Test
    fun theFooterModeIsStatedAndTheCardBodyScrolls() {
        val scene = source()
        assertTrue("the footer must be the real Show answer", scene.contains("R.string.show_answer"))
        assertTrue(
            "the scene must state it draws Classic mode",
            scene.contains("drawn in Classic mode")
        )
        assertTrue(scene.contains("val bodyScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains(".viewport(scroll)"))
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_study_bookmark.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_study_bookmark_hi.xml")
        val expected = setOf(
            "demo_study_bookmark_title",
            "demo_study_bookmark_body",
            "demo_study_bookmark_demo_description",
            "demo_study_bookmark_paper_title",
            "demo_study_bookmark_scope",
            "demo_study_bookmark_card_question",
            "demo_study_bookmark_option_a",
            "demo_study_bookmark_option_b",
            "demo_study_bookmark_option_c",
            "demo_study_bookmark_option_d"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
