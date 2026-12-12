package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the break-reminder what's-new demo scene.
 *
 * The scene redraws Study's break reminder on a slice of the main Study screen,
 * so these anchor the demo to the real feature's strings and structure. They
 * also pin the English/Hindi string keys one-for-one, because a missing
 * translation silently falls back at runtime.
 */
class WhatsNewBreakReminderDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/BreakReminderDemo.kt").readText()

    private fun res(path: String): String = File("src/main/res/$path").readText()

    private fun stringNames(xml: String): Set<String> =
        Regex("""name="([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toSet()

    @Test
    fun theSceneUsesTheRealBreakReminderAndStudyStrings() {
        val scene = source()
        // The suggestion and its actions are the real Study strings, not literals.
        assertTrue(
            "the break suggestion must use the real break_suggestion plural",
            scene.contains("R.plurals.break_suggestion")
        )
        assertTrue(
            "the take-break action must use the real Study string",
            scene.contains("R.string.study_polish_take_break")
        )
        assertTrue(
            "the dismiss action must use the real dismiss string",
            scene.contains("R.string.dismiss")
        )
        assertTrue(
            "the paused break state must use the real on-break string",
            scene.contains("R.string.study_polish_on_break")
        )
        assertTrue(
            "the paused break state must use the real resume string",
            scene.contains("R.string.study_polish_resume")
        )
        // The scene sits on the main Study screen, so it reuses the real
        // session/clock strings rather than inventing a parallel UI.
        assertTrue(
            "the header must show the real reviewed-this-session count",
            scene.contains("R.string.reviewed_this_session")
        )
        assertTrue(
            "the header must show the real session-elapsed minutes",
            scene.contains("R.plurals.session_elapsed_minutes")
        )
        assertTrue(
            "the header must show the real Done for now action",
            scene.contains("R.string.done_for_now")
        )
        assertTrue(
            "the clock must use the real clock-state strings",
            scene.contains("R.string.r2_study_clock_state") &&
                scene.contains("R.string.r2_study_clock_state_paused")
        )
        assertTrue(
            "the clock must show the real pause/resume and band labels",
            scene.contains("R.string.r2_study_pause") &&
                scene.contains("R.string.r2_study_resume")
        )
        // The band label is resolved through Study's own band resolver, so the
        // scene can never claim a band the real rule does not give the reading
        // it draws. This replaces the old literal-band assertion, which only
        // checked that one band string was named somewhere in the file.
        assertTrue(
            "the band must come from Study's own resolver",
            scene.contains("studyDwellBandRes(") && scene.contains("Study.dwellBand(")
        )
        assertFalse(
            "the scene must not hardcode a band label",
            scene.contains("stringResource(R.string.r2_study_band_")
        )
    }

    @Test
    fun theSceneStartsOnTheMainStudyScreenAndEndsOnBreakState() {
        val scene = source()
        // The suggestion is staged after a 10-card stretch, as the feature behaves.
        assertTrue("scene must stage the 10-card break moment", scene.contains("REVIEWED_COUNT = 10"))
        assertTrue("scene must register a Take a break target", scene.contains("TARGET_TAKE_BREAK"))
        // The break reminder appears during the sitting (not shown from the start).
        assertTrue("scene must model the break reminder appearing", scene.contains("showBreak"))
        assertTrue("script must reveal the break reminder after the sitting starts", scene.contains("showBreak = true"))
        // The final frame holds the paused break state with Resume visible.
        assertTrue("final frame must show the break state", scene.contains("onBreak = true"))
        assertTrue("final frame must hide the finger", scene.contains("finger.hide()"))
        assertTrue("scene must model the on-break state", scene.contains("var onBreak"))
        // Nitty-gritty: the header carries the study clock icon like the real
        // screen, which draws the FILLED timer. The guard used to require the
        // outlined variant, which froze the drift instead of catching it.
        assertTrue("scene must draw the study timer icon", scene.contains("Icons.Default.Timer"))
        assertFalse(
            "the clock must not draw Study's outlined timer variant",
            scene.contains("Icons.Outlined.Timer")
        )
    }

    @Test
    fun theHeaderKeepsStudysIconOrder() {
        val scene = source()
        // Study's header order is back, title, overflow, bookmark, Done
        // (StudyScreen.kt:1090-1241).
        val back = scene.indexOf("Icons.AutoMirrored.Filled.ArrowBack")
        val overflow = scene.indexOf("Icons.Default.MoreVert")
        val bookmark = scene.indexOf("Icons.Default.BookmarkBorder")
        assertTrue("the back arrow must come first", back >= 0)
        assertTrue(
            "the overflow must come before the bookmark",
            overflow in 0 until bookmark && back < overflow
        )
    }

    @Test
    fun theClockTintFollowsTheBandItsReadingEarns() {
        val scene = source()
        // The tint comes from the band colours by band, not a blanket primary.
        assertTrue("the clock must use the band colours", scene.contains("clockBandColors()"))
        assertTrue("the band must come from the real rule", scene.contains("Study.dwellBand("))
        assertFalse(
            "the clock must not be tinted with a blanket primary",
            scene.contains("tint = MaterialTheme.colorScheme.primary")
        )
        // The reading is formatted by the real clock formatter.
        assertTrue(scene.contains("Dwell.format("))
        assertFalse("the reading must not be a demo string", scene.contains("demo_break_reminder_clock_time"))
    }

    @Test
    fun theHeaderShowsThePaperTitleAndNoSubtitle() {
        val scene = source()
        // The real header's first line is the paper title; the second line is
        // the scope label, which a whole-paper sitting does not have.
        assertTrue(
            "the header must show the paper title",
            scene.contains("R.string.demo_break_reminder_paper_title")
        )
        assertFalse(
            "the header must not be titled with the mode name",
            scene.contains("stringResource(R.string.study)")
        )
        assertFalse(
            "the invented subtitle must be gone",
            scene.contains("demo_break_reminder_paper_subtitle")
        )
    }

    @Test
    fun theCardDrawsTheRealStudyCard() {
        val scene = source()
        // The reason chip, Study's option rows and the filled Check button.
        assertTrue("the card must carry a real reason chip", scene.contains("R.string.new_question"))
        assertTrue("option rows must use Study's shared OptionMark", scene.contains("OptionMark("))
        assertTrue(scene.contains("MaterialTheme.typography.bodyLarge"))
        assertTrue(scene.contains("heightIn(min = 48.dp)"))
        assertTrue("the footer must be the real filled Check button", scene.contains("R.string.check"))
        assertFalse(
            "the stand-in check label must be gone",
            scene.contains("demo_break_reminder_check_hint")
        )
        assertFalse("the card must not draw a divider", scene.contains("HorizontalDivider"))
        // The clock column draws the real Study clock and stays inert. The
        // behaviour is pinned, not the prose: the column carries no click, so
        // nothing fires when the finger crosses it.
        val clockColumn = scene
            .substringAfter("imageVector = Icons.Default.Timer,")
            .substringBefore("// The break reminder")
        assertTrue(
            "the clock column must draw the real Study clock",
            clockColumn.contains("Dwell.format(clockSeconds)")
        )
        assertFalse(
            "the inert clock column must carry no click",
            clockColumn.contains("clickable") || clockColumn.contains("onClick")
        )
    }

    /**
     * On a break the footer controls stand down enabled-looking no longer:
     * Check and the Guess switch are disabled while on break, the inert
     * Guess row sits above Check in the fixed Simplified footer, the card
     * body scrolls through the kit viewport, and the header icons ride
     * 48 dp targets like the real IconButtons.
     */
    @Test
    fun theFooterStandsDownOnBreakAndTheBodyScrolls() {
        val scene = source()
        assertTrue(scene.contains("R.string.guessing"))
        assertTrue(scene.contains("R.string.guessing_this_is_a_guess"))
        assertTrue(scene.contains("Icons.Filled.Casino"))
        assertTrue(
            "Check must be disabled on break, like the real button",
            scene.contains("enabled = !onBreak")
        )
        val footer = scene.substringAfter("private fun StudyQuestionCard(")
        assertTrue(
            "the footer switch must stand down on break too",
            footer.contains("enabled = !onBreak")
        )
        assertTrue(scene.contains("val bodyScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains(".viewport(scroll)"))
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
        // The header icons ride 48 dp boxes, back/overflow/bookmark alike.
        val header = scene.substringAfter("private fun StudyHeader(")
            .substringBefore("private fun StudyQuestionCard(")
        val boxes = Regex("""Modifier\.size\(48\.dp\)""").findAll(header).count()
        assertTrue("the header must draw three 48 dp icon boxes (was $boxes)", boxes >= 3)
    }

    @Test
    fun theBodyCopyStatesTheEveryTenRuleInBothLocales() {
        val en = res("values/strings_demo_break_reminder.xml")
        val hi = res("values-hi/strings_demo_break_reminder_hi.xml")
        val enBody = Regex("""<string name="demo_break_reminder_body">([^<]*)</string>""")
            .find(en)?.groupValues?.get(1).orEmpty()
        val hiBody = Regex("""<string name="demo_break_reminder_body">([^<]*)</string>""")
            .find(hi)?.groupValues?.get(1).orEmpty()
        assertTrue(
            "the English body must say every 10 cards reviewed",
            enBody.replace("\\'", "'").contains("After every 10 cards you've reviewed")
        )
        assertFalse("the old in-a-row wording must be gone", enBody.contains("in a row"))
        assertTrue("the Hindi body must state the every-ten rule", hiBody.contains("हर 10 कार्ड"))
        assertFalse("the old consecutive wording must be gone", hiBody.contains("लगातार 10"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnglishHindiKeys() {
        val en = stringNames(res("values/strings_demo_break_reminder.xml"))
        val hi = stringNames(res("values-hi/strings_demo_break_reminder_hi.xml"))
        val expected = setOf(
            "demo_break_reminder_title",
            "demo_break_reminder_body",
            "demo_break_reminder_demo_description",
            "demo_break_reminder_paper_title",
            "demo_break_reminder_card_question",
            "demo_break_reminder_option_a",
            "demo_break_reminder_option_b",
            "demo_break_reminder_option_c",
            "demo_break_reminder_option_d"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
