package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the why-this-card what's-new demo scene.
 *
 * The scene redraws Study's reason labels out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source instead and anchor on stable strings: the real reason-label resource
 * names StudyScreen uses and the warning icon the tricky/leech chip draws. The
 * string files are also checked for one-for-one en/hi key parity so the demo
 * never ships a missing translation.
 */
class WhatsNewWhyThisCardDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/WhyThisCardDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealReasonLabels() {
        val scene = source()
        // The three reason labels this feature explains, named by the same
        // strings StudyScreen renders for each reason.
        assertTrue(
            "the new-card label must use Study's new_question copy",
            scene.contains("R.string.new_question")
        )
        assertTrue(
            "the at-risk label must use Study's likely_to_be_forgotten_soon copy",
            scene.contains("R.string.likely_to_be_forgotten_soon")
        )
        assertTrue(
            "the tricky chip must use Study's you_keep_missing_this_one copy",
            scene.contains("R.string.you_keep_missing_this_one")
        )
        // The relearning label is Study's own step copy for a lapsed card.
        assertTrue(
            "the relearning label must use Study's relearning copy",
            scene.contains("R.string.study_polish_relearning_step")
        )
        // The tricky chip carries the same warning glyph as Study's LeeChip.
        assertTrue(
            "the tricky chip must use the warning icon",
            scene.contains("Icons.Default.Warning")
        )
    }

    @Test
    fun theSceneCyclesTheRealStudyStringsForEveryReason() {
        val scene = source()
        // The script visits every reason Study draws: new, at risk, learning,
        // relearning after a lapse, simply due (no label), and tricky.
        assertTrue("the scene must show the new reason", scene.contains("REASON_NEW"))
        assertTrue("the scene must show the at-risk reason", scene.contains("REASON_AT_RISK"))
        assertTrue("the scene must show the learning-step reason", scene.contains("REASON_LEARNING"))
        assertTrue("the scene must show the relearning reason", scene.contains("REASON_RELEARNING"))
        assertTrue("the scene must show the simply-due reason", scene.contains("REASON_DUE"))
        assertTrue("the scene must show the tricky reason", scene.contains("REASON_TRICKY"))
        // The learning label is the real one, resolved the way Study resolves it.
        assertTrue(
            "the learning step label must be the real Study string",
            scene.contains("R.string.learning_step")
        )
        // The final frame is the explanatory frame: it must leave a reason label
        // on the card with the finger hidden.
        assertTrue(
            "final frame must show the tricky reason label",
            scene.contains("reason = REASON_TRICKY")
        )
        assertTrue(
            "final frame must hide the finger",
            scene.contains("finger.hide()")
        )
    }

    @Test
    fun theCardDrawsStudysOptionRowsFromAppStrings() {
        val scene = source()
        // The paper title and the four option texts come from this demo's own
        // string resources, so the scene follows the locale — and reads no
        // other demo's file (WhatsNewDemoParityTest.everySceneReadsOnlyItsOwnDemoStrings).
        assertTrue(
            "the paper title must come from a string resource",
            scene.contains("R.string.demo_why_this_card_paper_title")
        )
        assertTrue(scene.contains("R.string.demo_why_this_card_option_a"))
        assertTrue(scene.contains("R.string.demo_why_this_card_option_d"))
        assertFalse(
            "the scene must not hardcode the paper title",
            scene.contains("Sample Bank — English +")
        )
        // Study's shared mark, wearing onSurface like Study's own mark colour,
        // with bodyLarge text (StudyScreen.kt:1527-1536, 1618-1625).
        assertTrue("option rows must use Study's shared OptionMark", scene.contains("OptionMark("))
        assertTrue(scene.contains("MaterialTheme.typography.bodyLarge"))
        assertFalse(
            "the option text must not use bodyMedium",
            scene.contains("MaterialTheme.typography.bodyMedium")
        )
    }

    @Test
    fun theClockReadsFromTheRealFormatter() {
        val scene = source()
        assertTrue("the clock must be formatted by Dwell.format", scene.contains("Dwell.format("))
        assertFalse("the clock must not read 0s", scene.contains("\"0s\""))
    }

    /**
     * The finger only points: the script never taps, because the real labels
     * are non-clickable text fixed by the card's pull state. The target sits
     * on the label box itself, each reason is shown on its own card, and the
     * footer is the full Simplified Guess row + Check below a scrolling body.
     */
    @Test
    fun theFingerPointsWithoutTappingOnDifferentCards() {
        val scene = source()
        assertFalse(
            "the script must never tap the non-clickable reason label",
            scene.contains("finger.tap()")
        )
        val cardFn = scene.indexOf("private fun QuestionReasonCard(")
        val target = scene.indexOf("demoTarget(targets, TARGET_REASON)")
        assertTrue(
            "the reason target must sit on the label box inside the card",
            cardFn >= 0 && target > cardFn
        )
        // A different sample card per reason, selected by the reason index.
        assertTrue(scene.contains("WHY_CARDS[reason]"))
        for (question in listOf(
            "demo_why_this_card_risk_question",
            "demo_why_this_card_learning_question",
            "demo_why_this_card_relearning_question",
            "demo_why_this_card_due_question",
            "demo_why_this_card_tricky_question"
        )) {
            assertTrue("each reason needs its own card stem: $question", scene.contains(question))
        }
        // The fixed Simplified footer: Guess row above Check.
        assertTrue(scene.contains("R.string.guessing"))
        assertTrue(scene.contains("R.string.guessing_this_is_a_guess"))
        assertTrue(scene.contains("Icons.Filled.Casino"))
        assertTrue(scene.contains("R.string.check"))
        // The card body scrolls through the kit viewport.
        assertTrue(scene.contains("val bodyScroll = remember { DemoScroll() }"))
        assertTrue(scene.contains(".viewport(bodyScroll)"))
        assertFalse("no inline scroll state may remain", scene.contains("rememberScrollState"))
        assertFalse("scenes scroll only through the kit viewport", scene.contains(".verticalScroll("))
        // The copy states the vocabulary completely, in both locales.
        val en = File("src/main/res/values/strings_demo_why_this_card.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_why_this_card_hi.xml").readText()
        assertTrue(en.contains("Relearning after a lapse"))
        assertTrue(en.contains("shows no label at all"))
        assertTrue(en.contains("cannot be tapped"))
        assertTrue(hi.contains("गलत होने के बाद फिर सीखना"))
        assertTrue(hi.contains("लेबल टैप नहीं"))
    }

    /**
     * The learning-step montage card is the bundled simple-questions sample
     * ("What is the SI unit of force?" — Joule / Newton / Watt / Pascal), so
     * option B is the unit's name, Newton. The misspelling "Newtown" must not
     * come back in either locale; Hindi न्यूटन already spells it correctly.
     */
    @Test
    fun theLearningCardSpellsNewtonCorrectly() {
        val en = File("src/main/res/values/strings_demo_why_this_card.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_why_this_card_hi.xml").readText()
        val optionB = Regex("""name="demo_why_this_card_learning_option_b">([^<]*)<""")
        assertEquals(
            "the English learning option must be Newton, as in simple_questions.json",
            "Newton",
            optionB.find(en)?.groupValues?.get(1)
        )
        assertEquals(
            "the Hindi learning option must be न्यूटन",
            "न्यूटन",
            optionB.find(hi)?.groupValues?.get(1)
        )
        assertFalse("the Newtown misspelling must not return", en.contains("Newtown"))
        assertFalse("the Newtown misspelling must not return", hi.contains("Newtown"))
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_why_this_card.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_why_this_card_hi.xml")
        val expected = setOf(
            "demo_why_this_card_title",
            "demo_why_this_card_body",
            "demo_why_this_card_demo_description",
            "demo_why_this_card_card_question",
            // The scene's own Study chrome: the paper title and the sample
            // question's four options.
            "demo_why_this_card_paper_title",
            "demo_why_this_card_option_a",
            "demo_why_this_card_option_b",
            "demo_why_this_card_option_c",
            "demo_why_this_card_option_d",
            // One card per reason beyond the first: its stem and four options.
            "demo_why_this_card_risk_question",
            "demo_why_this_card_risk_option_a",
            "demo_why_this_card_risk_option_b",
            "demo_why_this_card_risk_option_c",
            "demo_why_this_card_risk_option_d",
            "demo_why_this_card_learning_question",
            "demo_why_this_card_learning_option_a",
            "demo_why_this_card_learning_option_b",
            "demo_why_this_card_learning_option_c",
            "demo_why_this_card_learning_option_d",
            "demo_why_this_card_relearning_question",
            "demo_why_this_card_relearning_option_a",
            "demo_why_this_card_relearning_option_b",
            "demo_why_this_card_relearning_option_c",
            "demo_why_this_card_relearning_option_d",
            "demo_why_this_card_due_question",
            "demo_why_this_card_due_option_a",
            "demo_why_this_card_due_option_b",
            "demo_why_this_card_due_option_c",
            "demo_why_this_card_due_option_d",
            "demo_why_this_card_tricky_question",
            "demo_why_this_card_tricky_option_a",
            "demo_why_this_card_tricky_option_b",
            "demo_why_this_card_tricky_option_c",
            "demo_why_this_card_tricky_option_d"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
