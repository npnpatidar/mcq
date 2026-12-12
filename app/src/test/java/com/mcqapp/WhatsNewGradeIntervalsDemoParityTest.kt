package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new grade-intervals demo scene.
 *
 * The demo redraws Study's grade row with interval previews out of its own
 * composables. The instrumented test cannot run on this ARM64 host and CI is
 * x86_64-only for it, so this reads the source instead and anchors on stable
 * markers: the real strings and palette the grade row uses, the sample interval
 * previews that make the feature visible, and the effect the Good tap has in
 * the real screen (StudyViewModel.grade): the next card arrives unrevealed with
 * Show answer to tap again, and the reviewed tally grows by one.
 */
class WhatsNewGradeIntervalsDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringNames(path: String): Set<String> {
        val xml = File(path).readText()
        return Regex("""<string name="(demo_grade_intervals_[a-z0-9_]+)"""")
            .findAll(xml)
            .map { it.groupValues[1] }
            .toSet()
    }

    /** The body of one named string in a demo string file. */
    private fun stringBody(path: String, name: String): String =
        Regex("""<string name="$name">([^<]*)</string>""")
            .find(File(path).readText())
            ?.groupValues
            ?.get(1)
            .orEmpty()

    @Test
    fun theSceneUsesTheRealGradeRowBuildingBlocks() {
        val scene = source("GradeIntervalsDemo.kt")
        assertTrue(
            "the demo must be the expected composable",
            scene.contains("internal fun GradeIntervalsDemo(")
        )
        assertTrue("the demo must use the demo loop", scene.contains("DemoLoop("))
        assertTrue("the demo must use demo targets", scene.contains("DemoTargets()"))
        assertTrue("the demo must use the demo finger", scene.contains("DemoFinger()"))
        assertTrue(
            "the prompt must use the real Study recall string",
            scene.contains("R.string.how_well_did_you_recall_it")
        )
        assertTrue("grade labels must come from real strings", scene.contains("R.string.grade_again"))
        assertTrue("grade labels must come from real strings", scene.contains("R.string.grade_hard"))
        assertTrue("grade labels must come from real strings", scene.contains("R.string.grade_good"))
        assertTrue("grade labels must come from real strings", scene.contains("R.string.grade_easy"))
        assertTrue(
            "the grade buttons must use the theme grade palette",
            scene.contains("gradePaletteFor(")
        )
    }

    @Test
    fun theSceneShowsIntervalPreviewsAndTargetsTheGradeButtons() {
        val scene = source("GradeIntervalsDemo.kt")
        // The feature is the interval preview under each grade; the demo must
        // show a formatter-shaped sample for every button. IntervalFormat never
        // writes a "<" prefix and writes minutes below an hour, so the old
        // "<10m" spelling is exactly what the app cannot produce.
        assertTrue("previews must come from IntervalFormat", scene.contains("IntervalFormat.format("))
        assertFalse("a preview must not carry a \"<\" prefix", scene.contains("\"<10m\""))
        assertFalse("previews must not be bare literals", scene.contains("preview = \"5d\""))
        // The previews are the one shared computed set (Study.previewDelays for
        // the named q-fc-table state, defined in FlashcardRevealDemo): no day
        // literal of this demo's old 10m/2d/5d/12d set may remain, and every
        // grade reads the shared delay the flashcard demo reads.
        for (grade in listOf("AGAIN", "HARD", "GOOD", "EASY")) {
            assertTrue(
                "the $grade preview must read the shared computed delay",
                scene.contains("demoGradePreviewDelays.getValue(ReviewGrade.$grade)")
            )
        }
        for (literal in listOf(
            "IntervalFormat.format(10 *", "IntervalFormat.format(2 *",
            "IntervalFormat.format(5 *", "IntervalFormat.format(12 *"
        )) {
            assertFalse("no invented preview literal may remain: $literal", scene.contains(literal))
        }
        assertTrue("grade buttons must be demo targets", scene.contains("demoTarget(targets, TARGET_GRADE_AGAIN)"))
        assertTrue("grade buttons must be demo targets", scene.contains("demoTarget(targets, TARGET_GRADE_HARD)"))
        assertTrue("grade buttons must be demo targets", scene.contains("demoTarget(targets, TARGET_GRADE_GOOD)"))
        assertTrue("grade buttons must be demo targets", scene.contains("demoTarget(targets, TARGET_GRADE_EASY)"))
    }

    @Test
    fun theHeaderShowsThePaperTitleAndNoCounter() {
        val scene = source("GradeIntervalsDemo.kt")
        // The real header shows the paper title, never a mode name and never a
        // card counter, and a whole-paper sitting has no second line at all.
        assertTrue(
            "the title must be the sitting's paper title",
            scene.contains("R.string.demo_grade_intervals_paper_title")
        )
        assertFalse(
            "the header must not show the generic mode name",
            scene.contains("stringResource(R.string.study)")
        )
        assertFalse(
            "the header must not draw a hardcoded card counter",
            scene.contains("1 / 5")
        )
        // The middle column weights like the other study scenes.
        assertTrue(scene.contains(".weight(1f)"))
    }

    /**
     * The Good tap writes the review and pulls the next card
     * (StudyViewModel.grade), so the scene must answer it with the same
     * visible effect: the next card arrives unrevealed, the footer offers Show
     * answer again, and the header's reviewed tally grows to 1. A tap the
     * script leaves on the revealed card is a defect — the real button moved
     * the learner on.
     */
    @Test
    fun theGoodTapAnswersWithTheRealGradeEffect() {
        val scene = source("GradeIntervalsDemo.kt")
        assertTrue(
            "the scene must track the session's reviewed tally",
            scene.contains("var reviewed by remember { mutableIntStateOf(0) }")
        )
        assertTrue(
            "the tally must flow into the Study header the scene draws",
            scene.contains("DemoStudyTopBar(reviewed = reviewed)")
        )
        assertTrue(
            "the header must draw the real reviewed-this-session copy",
            scene.contains("R.string.reviewed_this_session")
        )
        // The tap on Good, then the effect it has in the real screen, in that
        // order inside the one DemoLoop block: unrevealed, then the tally.
        val goodTap = Regex(
            """(?s)moveTo\(targets\.center\(TARGET_GRADE_GOOD\)\).*?finger\.tap\(\).*?""" +
                """revealed = false.*?reviewed = 1"""
        )
        assertTrue(
            "the Good tap must reset the reveal so the next card arrives unrevealed",
            goodTap.containsMatchIn(scene)
        )
        // The footer follows the card: Show answer is offered again.
        assertTrue(
            "the unrevealed card must offer Show answer again",
            scene.contains("if (!revealed)")
        )
        assertTrue(
            "the footer must be the real Show answer",
            scene.contains("R.string.show_answer")
        )
        // The park frame is the explanatory one: the grade row is visible and
        // no card has been graded, so the tally still reads 0.
        val park = Regex("""(?s)finalFrame = \{.*?revealed = true.*?reviewed = 0""")
        assertTrue("the parked frame must stay on the revealed card", park.containsMatchIn(scene))
    }

    /**
     * The real grade buttons have no selected state — every one wears its own
     * solid palette container (GradeColors.kt, StudyScreen.kt's GradeButton) —
     * so the scene draws no tint of its own. The invented alpha was a state the
     * real row cannot show.
     */
    @Test
    fun theGradeButtonsWearTheirRealSolidPairAndNoInventedTint() {
        val scene = source("GradeIntervalsDemo.kt")
        assertTrue(
            "every button must wear the real palette container",
            scene.contains("containerColor = palette.container")
        )
        assertFalse(
            "no button may wear an invented alpha tint",
            scene.contains("palette.container.copy(")
        )
        assertFalse(
            "no selected-grade state may remain",
            scene.contains("selectedGrade")
        )
        assertFalse(
            "the demo grade button keeps no selected parameter",
            scene.contains("selected =")
        )
        // The grade row itself stays: this is a Study scene.
        assertTrue(
            "the scene must keep the grade row",
            scene.contains("R.string.how_well_did_you_recall_it")
        )
    }

    /**
     * The card copy describes the animation, and the animation now answers the
     * Good tap with the real grade effect, so the description names the tap and
     * what follows it — in both locales.
     */
    @Test
    fun theDescriptionNamesTheGoodTapAndItsEffectInBothLocales() {
        val en = stringBody(
            "src/main/res/values/strings_demo_grade_intervals.xml",
            "demo_grade_intervals_demo_description"
        )
        val hi = stringBody(
            "src/main/res/values-hi/strings_demo_grade_intervals_hi.xml",
            "demo_grade_intervals_demo_description"
        )
        assertTrue("the English description must name the Good tap", en.contains("Good is tapped"))
        assertTrue(
            "the English description must say the next card arrives unrevealed",
            en.contains("unrevealed")
        )
        assertTrue(
            "the English description must name Show answer again",
            en.contains("Show answer")
        )
        assertTrue("the Hindi description must name the tap", hi.contains("दबाया जाता है"))
        assertTrue(
            "the Hindi description must say the card is graded",
            hi.contains("ग्रेड")
        )
        assertTrue(
            "the Hindi description must say the answer is not shown again",
            hi.contains("बिना उत्तर दिखाए")
        )
    }

    /**
     * The header's two rows sit in one Column inside the Surface, as the real
     * header draws them. Material3 Surface lays its content out in a Box, so
     * two root Rows overlapped each other; the Column wrap is the fix, and
     * the clock's second line wears labelMedium like the real one.
     */
    @Test
    fun theHeaderRowsSitInOneColumnInsideTheSurface() {
        val scene = source("GradeIntervalsDemo.kt")
        val bar = scene.substringAfter("private fun DemoStudyTopBar(")
            .substringBefore("private fun DemoGradeIntervalButton(")
        val column = bar.indexOf("Column(modifier = Modifier.fillMaxWidth())")
        val firstRow = bar.indexOf("Row(")
        assertTrue("the header must wrap its rows in a Column", column >= 0)
        assertTrue(
            "the Column must open before the first header row",
            column in 0 until firstRow
        )
        assertTrue(
            "the stats row must still be drawn",
            bar.contains("R.string.reviewed_this_session")
        )
        assertTrue(
            "the clock second line must wear labelMedium",
            bar.contains("MaterialTheme.typography.labelMedium")
        )
        assertFalse(
            "no header line may wear labelSmall",
            bar.contains("MaterialTheme.typography.labelSmall")
        )
    }

    /**
     * The revealed heading/answer wear the real styles, no stem or answer is
     * line-capped, and the card body is a DemoScroll viewport with the grade
     * block in the fixed footer below it, as the real layout draws them.
     */
    @Test
    fun theRevealedCardUsesRealStylesAndTheFooterStaysFixed() {
        val scene = source("GradeIntervalsDemo.kt")
        val revealed = scene.substringAfter("R.string.r2_study_answer_heading")
            .substringBefore("R.string.how_well_did_you_recall_it")
        assertTrue("the answer must be bodyLarge", revealed.contains("MaterialTheme.typography.bodyLarge"))
        assertFalse("the heading must not be bolded", revealed.contains("FontWeight.SemiBold"))
        assertFalse("the heading must not be primary-coloured", revealed.contains("colorScheme.primary"))
        assertFalse("the answer must not be the variant colour", revealed.contains("onSurfaceVariant"))
        assertFalse("the question must not be line-capped", scene.contains("maxLines = 4"))
        assertTrue(
            "the card body must be a DemoScroll viewport",
            scene.contains("val bodyScroll = remember { DemoScroll() }") &&
                scene.contains(".viewport(bodyScroll)")
        )
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
    }

    @Test
    fun theRevealedCardShowsOnlyTheRealHeading() {
        val scene = source("GradeIntervalsDemo.kt")
        assertTrue(scene.contains("R.string.r2_study_answer_heading"))
        assertFalse(
            "the scene must not draw an invented answer label",
            scene.contains("demo_grade_intervals_answer_label")
        )
        assertFalse("the revealed card must not draw a divider", scene.contains("HorizontalDivider"))
    }

    @Test
    fun englishAndHindiDemoStringsMatchKeys() {
        val en = stringNames("src/main/res/values/strings_demo_grade_intervals.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_grade_intervals_hi.xml")
        val expected = setOf(
            "demo_grade_intervals_title",
            "demo_grade_intervals_body",
            "demo_grade_intervals_demo_description",
            "demo_grade_intervals_card_question",
            "demo_grade_intervals_card_answer",
            "demo_grade_intervals_paper_title"
        )
        assertEquals("English demo string keys must match the expected set", expected, en)
        assertEquals("English and Hindi demo string keys must match", en, hi)
    }
}
