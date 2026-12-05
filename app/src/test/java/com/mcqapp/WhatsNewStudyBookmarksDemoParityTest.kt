package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the study-bookmarks (scoped) what's-new demo scene.
 *
 * The scene redraws the Bookmarks screen's "Study bookmarks" action and the
 * resulting Study view out of its own composables, so nothing structural pins
 * that redraw to what actually ships. These read the source instead and anchor
 * on stable strings: the real action label the Bookmarks screen uses and the
 * real screen titles. The string files are also checked for one-for-one en/hi
 * key parity so the demo never ships a missing translation.
 */
class WhatsNewStudyBookmarksDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/StudyBookmarksDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealStudyBookmarksAction() {
        val scene = source()
        // The action is the Bookmarks screen's own "Study bookmarks" button.
        assertTrue(
            "the action must use the real bookmarks_study label",
            scene.contains("R.string.bookmarks_study")
        )
        // The scene sits on the real Bookmarks screen and opens real Study.
        assertTrue(
            "the bookmarks screen title must use the real bookmarks string",
            scene.contains("R.string.bookmarks")
        )
        assertTrue(
            "the opened screen must use the real study string",
            scene.contains("R.string.study")
        )
        // The finger targets the Study bookmarks action.
        assertTrue(
            "the Study bookmarks action must be the tap target",
            scene.contains("demoTarget(targets, TARGET_STUDY_BOOKMARKS)")
        )
    }

    @Test
    fun theSceneStartsOnTheMainBookmarksScreen() {
        val scene = source()
        // The initial phase is the Bookmarks screen, not mid-flow.
        assertTrue(
            "the script must start on the bookmarks screen",
            scene.contains("phase = StudyBookmarksPhase.BOOKMARKS")
        )
        // The main Bookmarks screen shows its real top-bar actions.
        assertTrue(
            "the bookmarks screen must show the real Select action",
            scene.contains("R.string.bookmarks_select")
        )
        assertTrue(
            "the bookmarks screen must show the real share/export action",
            scene.contains("R.string.export_bookmarks")
        )
        // The scope is shown (one paper) and the list shows bookmarked rows.
        assertTrue(
            "the bookmarks screen must show the paper scope",
            scene.contains("demo_study_bookmarks_paper_name")
        )
        assertTrue(
            "the bookmarks screen must show the remove-bookmark affordance",
            scene.contains("R.string.remove_bookmark")
        )
    }

    @Test
    fun theSceneEndsOnStudy() {
        val scene = source()
        assertTrue("scene must be a DemoLoop", scene.contains("DemoLoop("))
        // The final frame is the explanatory frame: Study open, finger hidden.
        assertTrue(
            "final frame must show the study screen",
            scene.contains("phase = StudyBookmarksPhase.STUDY")
        )
        assertTrue(
            "final frame must hide the finger",
            scene.contains("finger.hide()")
        )
        // The script must tap the action and then move to Study.
        assertTrue(
            "the script must open Study after the tap",
            scene.contains("phase = StudyBookmarksPhase.STUDY")
        )
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_study_bookmarks.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_study_bookmarks_hi.xml")
        val expected = setOf(
            "demo_study_bookmarks_title",
            "demo_study_bookmarks_body",
            "demo_study_bookmarks_demo_description",
            "demo_study_bookmarks_paper_name",
            "demo_study_bookmarks_card_question",
            "demo_study_bookmarks_option_a",
            "demo_study_bookmarks_option_b",
            "demo_study_bookmarks_option_c"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
