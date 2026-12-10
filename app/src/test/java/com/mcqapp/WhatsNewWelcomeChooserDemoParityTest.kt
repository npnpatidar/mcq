package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the first-run welcome chooser what's-new demo.
 *
 * The scene redraws the welcome chooser out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and anchor on the stable string names the real chooser uses, plus
 * the en/hi key parity for the demo's own strings.
 */
class WhatsNewWelcomeChooserDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealWelcomeChooserLabels() {
        val scene = source("WelcomeChooserDemo.kt")
        // The real chooser names its title, body, and the three options with
        // these strings (LibraryScreen's first-run AlertDialog).
        assertTrue(
            "the scene must use the real chooser title",
            scene.contains("R.string.of_welcome_title")
        )
        assertTrue(
            "the scene must use the real chooser body",
            scene.contains("R.string.of_welcome_body")
        )
        assertTrue(
            "the scene must use the real sample option",
            scene.contains("R.string.of_welcome_sample")
        )
        assertTrue(
            "the scene must use the real create option",
            scene.contains("R.string.of_welcome_create")
        )
        assertTrue(
            "the scene must use the real import option",
            scene.contains("R.string.of_welcome_import")
        )
    }

    @Test
    fun theSampleOutcomeAndCardMatchTheRealOnes() {
        val scene = source("WelcomeChooserDemo.kt")
        // "Try the sample" loads the sample and then opens Study; the scene
        // plays the loaded library and its card copy says where the app goes.
        val body = File("src/main/res/values/strings_demo_welcome_chooser.xml").readText()
        assertTrue(
            "the card copy must say the sample opens in Study",
            body.contains("Study")
        )
        assertTrue(
            "the description must say the app leaves the library for Study",
            body.contains("first card") && body.contains("Study")
        )
        // The sample paper is the real paper card, not a two-line stand-in.
        assertTrue(
            "the sample card must show the real Study action",
            scene.contains("Icon(Icons.Default.PlayArrow, contentDescription = null)")
        )
        assertTrue(
            "the sample card must show the real Test action",
            scene.contains("Text(stringResource(R.string.of_test))")
        )
        assertTrue(
            "the sample card must show the real Browse action",
            scene.contains("Text(stringResource(R.string.of_browse))")
        )
        assertTrue(
            "the sample card's summary must use the real question plural",
            scene.contains("R.plurals.r2_lib_questions_count")
        )
        val metaKeys = stringKeys("src/main/res/values/strings_demo_welcome_chooser.xml")
        assertFalse(
            "the two-line demo meta string must be gone",
            metaKeys.contains("demo_welcome_chooser_sample_meta")
        )
    }

    @Test
    fun theChooserIsTheRealFirstRunAlertDialog() {
        val scene = source("WelcomeChooserDemo.kt")
        // The real first-run chooser is a Material 3 AlertDialog, with "Try
        // the sample" as the confirm action and Create/Import in the dismiss
        // column.
        assertTrue(
            "the chooser must be the real AlertDialog",
            scene.contains("AlertDialog(")
        )
        assertTrue(
            "the confirm action must be Try the sample",
            scene.contains("confirmButton = {")
        )
        assertTrue(
            "Create and Import must sit in the dismiss column",
            scene.contains("dismissButton = {")
        )
        assertFalse(
            "the chooser must not be a stand-in Card again",
            scene.contains("CardDefaults.cardElevation")
        )
        // The three options stay demo targets, and the order is unchanged.
        assertTrue(
            "the three options must stay demo targets",
            scene.contains("demoTarget(targets, TARGET_SAMPLE)") &&
                scene.contains("demoTarget(targets, TARGET_CREATE)") &&
                scene.contains("demoTarget(targets, TARGET_IMPORT)")
        )
    }

    @Test
    fun theSceneShowsTheFullLibraryFirstRunEntry() {
        val scene = source("WelcomeChooserDemo.kt")
        // The demo must open on the real first-run library entry, not a bare
        // dialog snippet: the library top bar and empty state anchor it.
        assertTrue("the scene must show the library title", scene.contains("R.string.mcq_app"))
        assertTrue(
            "the scene must show the empty-library state",
            scene.contains("R.string.no_papers_yet")
        )
        assertTrue(
            "the scene must show the load-sample shortcut from the empty state",
            scene.contains("R.string.load_sample_paper")
        )
    }

    /**
     * Round 9: the sample tap must play its real effect. The real action
     * loads the sample and then opens its first card in Study
     * (LibraryViewModel.trySampleAndStudy), so the scene draws that study
     * screen after the library shows the loaded paper.
     */
    @Test
    fun theSampleTapOpensTheLoadedSampleInStudy() {
        val scene = source("WelcomeChooserDemo.kt")
        // The script: the sample tap is answered with the chooser closing, the
        // library showing the paper, and then Study opening on it.
        val sampleTap = scene.indexOf("finger.moveTo(targets.center(TARGET_SAMPLE))")
        assertTrue("the sample tap must close the chooser", scene.indexOf("dialogVisible = false") > sampleTap)
        assertTrue(
            "the sample tap must load the paper into the library",
            scene.indexOf("sampleLoaded = true") > sampleTap
        )
        assertTrue(
            "the sample tap must open Study on the loaded paper",
            scene.indexOf("studyOpen = true") > sampleTap
        )
        // The study frame is the real study screen: its header actions, its
        // card and its pre-reveal footer.
        assertTrue(
            "the study frame must draw the real Done action",
            scene.contains("R.string.done_for_now")
        )
        assertTrue(
            "the study frame must draw the real bookmark toggle",
            scene.contains("R.string.bookmark_question")
        )
        assertTrue(
            "the study frame must draw the real guess row and Check action",
            scene.contains("R.string.guessing") && scene.contains("R.string.check")
        )
        // The parked frame stays on the chooser, as its copy says.
        assertTrue(
            "the final frame must park on the open chooser",
            scene.contains("studyOpen = false")
        )
    }

    /**
     * WC-1/WC-2/WC-3/WC-4: the sample card and its first Study card are the
     * bundled asset's own content (Sample Bank — English + हिन्दी, 66
     * questions, 20 min, -0.25; the states-of-matter multi-correct card),
     * the library beat is a flash, and the Study header carries its stats
     * row. Each pin fails on the old invented-card scene.
     */
    @Test
    fun theSampleCardAndStudyCardAreTheBundledAssetsOwn() {
        val scene = source("WelcomeChooserDemo.kt")
        assertTrue(
            "the sample title must be the asset's stored bilingual title",
            scene.contains("Sample Bank — English + हिन्दी")
        )
        assertTrue(
            "the sample counts must be the asset's 66 / 20 / 0.25",
            scene.contains("private const val SAMPLE_QUESTIONS = 66") &&
                scene.contains("private const val SAMPLE_MINUTES = 20") &&
                scene.contains("private const val SAMPLE_NEGATIVE = 0.25")
        )
        assertTrue(
            "the card must show the sample's stored description line",
            scene.contains("SAMPLE_DESCRIPTION") && scene.contains("A showcase bank:")
        )
        assertTrue(
            "the card summary must carry the real negative term",
            scene.contains("R.string.r2_lib_negative, SAMPLE_NEGATIVE")
        )
        assertTrue(
            "the Study card must be the asset's states-of-matter question",
            scene.contains("Which two statements about the states of matter are correct?")
        )
        assertTrue(
            "the Study card must draw all four stored options",
            scene.contains("SAMPLE_STUDY_OPTION_A") && scene.contains("SAMPLE_STUDY_OPTION_B") &&
                scene.contains("SAMPLE_STUDY_OPTION_C") && scene.contains("SAMPLE_STUDY_OPTION_D")
        )
        assertTrue(
            "the multi-correct card must draw square marks",
            scene.contains("OptionMark(mark = \"▢\"")
        )
        assertFalse(
            "the invented continents question must not return",
            scene.contains("continents") ||
                File("src/main/res/values/strings_demo_welcome_chooser.xml").readText()
                    .contains("continents")
        )
        assertFalse(
            "no localized demo string may name the sample paper any more",
            scene.contains("R.string.demo_welcome_chooser_sample_name") ||
                scene.contains("R.string.demo_welcome_chooser_study_question")
        )
        // The library beat is a flash before Study, as the real same-step
        // queue (LibraryViewModel.kt:1292-1296) makes it.
        assertTrue(
            "the library load beat must be short",
            scene.contains("delay(500)")
        )
        assertFalse(
            "the old 1600ms library interstitial must not return",
            scene.contains("delay(1600)")
        )
        // The Study header carries its always-present stats/clock row and
        // the NEW reason label of a never-studied card.
        assertTrue(
            "the Study frame must draw the stats/clock row",
            scene.contains("R.string.reviewed_this_session") &&
                scene.contains("R.plurals.session_elapsed_minutes") &&
                scene.contains("R.string.r2_study_clock_state")
        )
        assertTrue(
            "the fresh sample card must carry its NEW reason label",
            scene.contains("R.string.new_question")
        )
        // The loaded card sits in the real 16dp-padded library list.
        assertTrue(
            "the loaded sample must use the real 16dp list padding",
            scene.contains(".padding(horizontal = 16.dp, vertical = 10.dp)")
        )
    }

    @Test
    fun theSceneTargetsTheSampleOption() {
        val scene = source("WelcomeChooserDemo.kt")
        assertTrue(
            "sample option must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SAMPLE)")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_welcome_chooser.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_welcome_chooser_hi.xml")
        assertEquals("en/hi demo_welcome_chooser key sets must match", en, hi)
        assertTrue("expected demo_welcome_chooser title", en.contains("demo_welcome_chooser_title"))
        assertTrue("expected demo_welcome_chooser body", en.contains("demo_welcome_chooser_body"))
        assertTrue(
            "expected demo_welcome_chooser description",
            en.contains("demo_welcome_chooser_demo_description")
        )
        assertFalse(
            "the bundled sample's stored title is a drawable constant, not a demo string",
            en.contains("demo_welcome_chooser_sample_name")
        )
        assertFalse(
            "the sample's stored study card is drawn from asset constants, not demo strings",
            en.contains("demo_welcome_chooser_study_question") ||
                en.contains("demo_welcome_chooser_study_option_a")
        )
        assertFalse(
            "the two-line sample meta string is gone",
            en.contains("demo_welcome_chooser_sample_meta")
        )
    }
}
