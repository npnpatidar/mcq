package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the study-bookmarks (scoped) what's-new demo scene.
 *
 * The scene redraws the Bookmarks screen's icon-only Study action and the
 * resulting Study view out of its own composables, so nothing structural pins
 * that redraw to what actually ships. These read the source instead and anchor
 * on stable strings: the real action labels the Bookmarks screen uses as the
 * icons' content descriptions and the real screen titles. The string files
 * are also checked for one-for-one en/hi key parity so the demo never ships a
 * missing translation.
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
        // The action is the Bookmarks screen's own icon-only Study button:
        // the bookmarks_study string names its play icon, it is not shown
        // as visible text.
        assertTrue(
            "the action must use the real bookmarks_study label",
            scene.contains("R.string.bookmarks_study")
        )
        assertTrue(
            "the Study action must be the real play icon",
            scene.contains("Icons.Default.PlayArrow")
        )
        assertTrue(
            "the Study action must name itself via bookmarks_study",
            scene.contains(
                "contentDescription = stringResource(R.string.bookmarks_study)"
            )
        )
        assertFalse(
            "the Study label must not be shown as visible text",
            scene.contains("Text(stringResource(R.string.bookmarks_study))")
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
        // The finger targets the Study icon itself. The demo draws it as a
        // non-focusable 48.dp Box stand-in, not a no-op IconButton: a
        // focusable control that does nothing would be flagged by the
        // accessibility guard.
        assertTrue(
            "the Study icon must be the tap target",
            scene.contains("demoTarget(targets, TARGET_STUDY_BOOKMARKS)")
        )
        assertFalse(
            "the demo top bar must not use no-op IconButtons",
            scene.contains("IconButton(onClick = {})")
        )
        assertFalse(
            "the demo top bar must not use IconButtons at all",
            scene.contains("IconButton(")
        )
        assertTrue(
            "the Study tap target must sit on a 48.dp Box holding the PlayArrow icon",
            Regex(
                """Box\(\s+modifier = Modifier\s+\.size\(48\.dp\)\s+""" +
                    """\.demoTarget\(targets, TARGET_STUDY_BOOKMARKS\),\s+""" +
                    """contentAlignment = Alignment\.Center\s+\) \{\s+""" +
                    """Icon\(\s+imageVector = Icons\.Default\.PlayArrow.*?""" +
                    """contentDescription = stringResource\(R\.string\.bookmarks_study\)""",
                RegexOption.DOT_MATCHES_ALL
            ).containsMatchIn(scene)
        )
        val targetIndex = scene.indexOf("demoTarget(targets, TARGET_STUDY_BOOKMARKS)")
        val playIndex = scene.indexOf("Icons.Default.PlayArrow")
        assertTrue(
            "the tap target must sit on the Study icon",
            targetIndex >= 0 && playIndex > targetIndex && playIndex - targetIndex < 300
        )
    }

    @Test
    fun theTopBarActionsAreIconOnlyLikeTheRealScreen() {
        val scene = source()
        // Select is icon-only too, named by bookmarks_select on its icon.
        assertTrue(
            "the Select action must be the real checklist icon",
            scene.contains("Icons.Default.Checklist")
        )
        assertTrue(
            "the Select action must name itself via bookmarks_select",
            scene.contains(
                "contentDescription = stringResource(R.string.bookmarks_select)"
            )
        )
        assertFalse(
            "the Select label must not be shown as visible text",
            scene.contains("Text(stringResource(R.string.bookmarks_select))")
        )
        // Select is a 48.dp Box stand-in holding its icon, like Study.
        assertTrue(
            "the Select icon must sit in a 48.dp Box stand-in with bookmarks_select",
            Regex(
                """Box\(modifier = Modifier\.size\(48\.dp\), contentAlignment = Alignment\.Center\) \{\s+""" +
                    """Icon\(\s+imageVector = Icons\.Default\.Checklist.*?""" +
                    """contentDescription = stringResource\(R\.string\.bookmarks_select\)""",
                RegexOption.DOT_MATCHES_ALL
            ).containsMatchIn(scene)
        )
        // The top bar keeps the real order: Study (PlayArrow) before Select.
        val playIndex = scene.indexOf("Icons.Default.PlayArrow")
        val checklistIndex = scene.indexOf("Icons.Default.Checklist")
        assertTrue(
            "the Study action must come before the Select action",
            playIndex >= 0 && checklistIndex > playIndex
        )
        assertFalse(
            "no top-bar action may be a text button",
            scene.contains("TextButton(")
        )
        assertFalse(
            "no top-bar action may be a no-op IconButton",
            scene.contains("IconButton(")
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
        // The main Bookmarks screen shows its real icon-only top-bar actions.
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
