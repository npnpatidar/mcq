package com.mcqapp

import org.junit.Assert.assertEquals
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
