package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the what's-new grade-intervals demo scene.
 *
 * The demo redraws Study's grade row with interval previews out of its own
 * composables. The instrumented test cannot run on this ARM64 host and CI is
 * x86_64-only for it, so this reads the source instead and anchors on stable
 * markers: the real strings and palette the grade row uses, and the sample
 * interval previews that make the feature visible.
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
        // show a plausible sample for every button.
        assertTrue("Again interval preview must be shown", scene.contains("\"<10m\""))
        assertTrue("Hard interval preview must be shown", scene.contains("\"2d\""))
        assertTrue("Good interval preview must be shown", scene.contains("\"5d\""))
        assertTrue("Easy interval preview must be shown", scene.contains("\"12d\""))
        assertTrue("grade buttons must be demo targets", scene.contains("demoTarget(targets, TARGET_GRADE_AGAIN)"))
        assertTrue("grade buttons must be demo targets", scene.contains("demoTarget(targets, TARGET_GRADE_HARD)"))
        assertTrue("grade buttons must be demo targets", scene.contains("demoTarget(targets, TARGET_GRADE_GOOD)"))
        assertTrue("grade buttons must be demo targets", scene.contains("demoTarget(targets, TARGET_GRADE_EASY)"))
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
            "demo_grade_intervals_answer_label",
            "demo_grade_intervals_card_answer"
        )
        assertEquals("English demo string keys must match the expected set", expected, en)
        assertEquals("English and Hindi demo string keys must match", en, hi)
    }
}
