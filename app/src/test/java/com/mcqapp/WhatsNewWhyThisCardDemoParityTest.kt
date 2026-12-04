package com.mcqapp

import org.junit.Assert.assertEquals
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
        // The tricky chip carries the same warning glyph as Study's LeeChip.
        assertTrue(
            "the tricky chip must use the warning icon",
            scene.contains("Icons.Default.Warning")
        )
    }

    @Test
    fun theSceneCyclesReasonsAndEndsOnAVisibleLabel() {
        val scene = source()
        // The script cycles through all three reasons so the difference is visible.
        assertTrue("the scene must show the new reason", scene.contains("REASON_NEW"))
        assertTrue("the scene must show the at-risk reason", scene.contains("REASON_AT_RISK"))
        assertTrue("the scene must show the tricky reason", scene.contains("REASON_TRICKY"))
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
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_why_this_card.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_why_this_card_hi.xml")
        val expected = setOf(
            "demo_why_this_card_title",
            "demo_why_this_card_body",
            "demo_why_this_card_demo_description",
            "demo_why_this_card_card_question"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
