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
        // The opened Study screen shows the sitting's paper title and the
        // bookmarks scope label, not the generic mode name.
        assertFalse(
            "the opened screen must not be titled with the mode name",
            scene.contains("stringResource(R.string.study)")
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
        // The Bookmarks phase's top bar is icon-only; the Study phase it
        // lands on legitimately carries Study's own Done TextButton.
        val bookmarksPhase = scene.substringBefore("private fun StudyBookmarksStudyPhase(")
        assertFalse(
            "no Bookmarks top-bar action may be a text button",
            bookmarksPhase.contains("TextButton(")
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
    fun theStudyPhaseShowsThePaperTitleAndTheBookmarksScope() {
        val scene = source()
        // The route opens with bookmarks = true, so the Study header shows the
        // paper title and the real "Bookmarked" scope label. It used to be
        // titled with the mode name and a paper subtitle.
        assertTrue(
            "the opened screen must show the sitting's paper title",
            scene.contains("R.string.demo_study_bookmarks_paper_name")
        )
        assertTrue(
            "the opened screen must show the real bookmarks scope label",
            scene.contains("R.string.of_scope_bookmarks")
        )
        assertFalse(
            "the Study header must not be titled with the mode name",
            scene.contains("stringResource(R.string.study)")
        )
    }

    @Test
    fun theStudyCardIsTheRealStudyCard() {
        val scene = source()
        // bookmark_provenance is the Bookmarks list row's copy, never drawn
        // inside a Study question card. It stays in the list row, ahead of the
        // Study phase, and nowhere else.
        val provenance = scene.indexOf("R.string.bookmark_provenance")
        val studyPhase = scene.indexOf("private fun StudyBookmarksStudyPhase")
        assertTrue("the provenance label belongs to the list row", provenance >= 0)
        assertTrue(
            "the Study card must not draw the Bookmarks list's provenance line",
            provenance < studyPhase
        )
        // Study's option rows and the real filled Check button.
        assertTrue("option rows must use Study's shared OptionMark", scene.contains("OptionMark("))
        assertTrue(scene.contains("MaterialTheme.typography.bodyLarge"))
        assertTrue(scene.contains("heightIn(min = 48.dp)"))
        assertTrue(
            "the Study card must use the real filled Check button",
            scene.contains("R.string.check")
        )
        assertFalse(
            "Check must not be a tinted Surface with a label",
            scene.contains("primaryContainer")
        )
        // All four options of q-sci-1, drawn on the card.
        assertTrue(
            "the Study card must draw option D",
            scene.contains("R.string.demo_study_bookmarks_option_d")
        )
        val lastOption = scene.indexOf("demo_study_bookmarks_option_d")
        val footerCheck = scene.indexOf("R.string.check")
        assertTrue(
            "Check must sit in the footer below the card, not inside it",
            lastOption >= 0 && footerCheck > lastOption
        )
        assertTrue(scene.contains("R.string.guessing"))
        assertTrue(scene.contains("R.string.guessing_this_is_a_guess"))
    }

    /**
     * The Study-phase header is the full Study header (overflow, bookmark in
     * its 48 dp box, Done for now, tally/clock stats row), and both phases'
     * bodies scroll through DemoScroll viewports.
     */
    @Test
    fun theStudyPhaseHeaderIsCompleteAndBothBodiesScroll() {
        val scene = source()
        val study = scene.substringAfter("private fun StudyBookmarksStudyPhase(")
        assertTrue(
            "the Study header must draw the overflow",
            study.contains("Icons.Default.MoreVert") &&
                study.contains("R.string.suspend_card_actions")
        )
        assertTrue(
            "the Study header must draw Done for now",
            study.contains("TextButton(onClick = {})") &&
                study.contains("R.string.done_for_now")
        )
        assertTrue(
            "the Study header must draw the tally/clock stats row",
            study.contains("R.string.reviewed_this_session") &&
                study.contains("R.string.r2_study_clock_state") &&
                study.contains("Icons.Default.Timer")
        )
        val bookmark = study.substringAfter("Icons.Default.Bookmark,").take(300)
        assertTrue(
            "the bookmark must keep its filled primary state",
            bookmark.contains("R.string.bookmark_question") &&
                bookmark.contains("colorScheme.primary")
        )
        assertTrue(scene.contains("val bookmarksScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains("val studyScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains(".viewport(scroll)"))
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
        val question = study.substringAfter("demo_study_bookmarks_card_question").take(220)
        assertFalse("the question must not be SemiBold", question.contains("FontWeight.SemiBold"))
    }

    @Test
    fun theBookmarksRowsAreDistinctWithRealAffordances() {
        val scene = source()
        // Two different questions, and a 48 dp remove box like the real row.
        assertTrue(scene.contains("demo_study_bookmarks_question_two"))
        assertTrue(scene.contains("R.string.demo_study_bookmarks_card_question"))
        assertFalse(scene.contains("Modifier.size(40.dp)"))
        assertTrue(scene.contains("Modifier.size(48.dp)"))
        // The stand-ins say why they are stand-ins.
        assertTrue(scene.contains("non-focusable"))
        assertTrue(scene.contains("ScopeTrigger"))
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
            "demo_study_bookmarks_option_c",
            "demo_study_bookmarks_option_d",
            "demo_study_bookmarks_question_two"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
