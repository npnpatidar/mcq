package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the "Match in" field-ticks what's-new demo scene.
 *
 * The scene redraws the Match-in chips and a matching result out of its own
 * composables, so nothing structural pins it to what actually ships. These read
 * the source instead and anchor on the stable strings and helpers the real
 * search controls use. The string files are also checked for one-for-one en/hi
 * key parity so the demo never ships a missing translation.
 */
class WhatsNewMatchInFieldsDemoParityTest {

    private fun source(): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/MatchInFieldsDemo.kt").readText()

    private fun stringNames(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealMatchInControls() {
        val scene = source()
        // The real control carries no leading "Match in" label (MatchInControls:
        // "No leading \"Match in\" label: the chips name their own fields"), so
        // the deleted label string must not reappear in the scene; the chips
        // themselves are the label. The "All six" reset chip comes from the
        // real search UI.
        assertFalse(
            "the scene must not render the removed Match-in label",
            scene.contains("R.string.search_match_in")
        )
        assertTrue(
            "the scene must use the real All-six chip label",
            scene.contains("R.string.search_match_all_six")
        )
        // The field chips come from the real display order and labels.
        assertTrue(
            "the scene must render chips from the real ordered field list",
            scene.contains("orderedMatchFields")
        )
        assertTrue(
            "the scene must use the real field label helper",
            scene.contains("matchFieldLabelRes")
        )
        // The "All six" state is the real all-fields set.
        assertTrue(
            "the scene must model the All-six state with the real MatchField.All set",
            scene.contains("MatchField.All")
        )
        // A fresh search starts from the real default subset (question text +
        // correct option), not from every field ticked.
        assertTrue(
            "the scene must start on the real MatchField.Default selection",
            scene.contains("mutableStateOf(MatchField.Default)")
        )
        assertFalse(
            "the scene must not start from the all-fields selection",
            scene.contains("mutableStateOf(MatchField.All)")
        )
    }

    @Test
    fun theSceneLooksLikeTheRealSearchScreen() {
        val scene = source()
        // The demo is the main Search screen in context, not a popup snippet.
        assertTrue(
            "the scene must show the real Search screen title",
            scene.contains("R.string.search_all_papers")
        )
        assertTrue(
            "the scene must show the real search field label",
            scene.contains("R.string.search_text_or_tags")
        )
        assertTrue(
            "the scene must show the real scope entry point",
            scene.contains("R.string.search_filter_all_papers")
        )
        // Real screen icons: back, clear query, and bookmark on the result row.
        assertTrue("the scene must show the back icon", scene.contains("Icons.AutoMirrored.Filled.ArrowBack"))
        assertTrue("the scene must show the clear-search icon", scene.contains("Icons.Default.Close"))
        assertTrue("the scene must show a bookmark icon", scene.contains("Icons.Default.BookmarkBorder"))
    }

    @Test
    fun theSceneShowsAMatchPillAndReactsToTags() {
        val scene = source()
        // The result is labelled with the real match-kind pill for a tag hit.
        assertTrue(
            "the scene must show the real match-kind pill",
            scene.contains("MatchKindPill")
        )
        assertTrue(
            "the sample match must be a Tags hit (q-sci-1 states-of-matter)",
            scene.contains("MatchField.TAGS")
        )
        // The script resets to the fresh-search default before the first tap,
        // so each pass starts where a real search starts.
        assertTrue(
            "the script must reset to the real MatchField.Default selection",
            scene.contains("selected = MatchField.Default")
        )
        // Unticking Tags removes the match, so the scene shows the real no-matches state.
        assertTrue(
            "the scene must show the real no-matches state when the tag field is off",
            scene.contains("R.string.no_matches")
        )
        assertTrue(
            "unticking Tags must drop only Tags from the all-fields selection",
            scene.contains("selected = MatchField.All - MatchField.TAGS")
        )
        // The Tags chip is the one the finger taps.
        assertTrue(
            "the Tags chip must be a demo target",
            scene.contains("demoTarget(targets, TARGET_TAGS)")
        )
        // The script turns every field on from the default — and back on after
        // unticking Tags — via the All-six chip.
        assertTrue(
            "the All-six chip must be a demo target",
            scene.contains("demoTarget(targets, TARGET_ALL)")
        )
    }

    @Test
    fun theSceneHasNoInnerScrollAndNoExtraEdges() {
        val scene = source()
        // The real Search screen keeps its list as the only vertical
        // scrollable, below the fixed field/chips/bulk/scope chrome. The
        // scene mirrors that: results sit in the one DemoScroll viewport.
        assertTrue(
            "the scene must own a DemoScroll for its results region",
            scene.contains("val scroll = remember { DemoScroll() }")
        )
        assertTrue(
            "the results must sit in the scroll viewport",
            scene.contains(".viewport(scroll)")
        )
        // No nested rounded surface and no divider inside the stage's own
        // rounded box: two nested edges are not on the real screen.
        assertFalse(
            "the scene must not draw an extra horizontal divider",
            scene.contains("HorizontalDivider(")
        )
        assertFalse(
            "the scene must not round its own surface shape",
            scene.contains("RoundedCornerShape(")
        )
    }

    @Test
    fun theResultRowsFollowTheRealSearchRowShape() {
        val scene = source()
        // The preview is capped at two lines, exactly as the real row caps it.
        assertTrue(
            "the result preview must cap at two lines",
            scene.contains("maxLines = 2")
        )
        assertFalse(
            "the result preview must not allow three lines",
            scene.contains("maxLines = 3")
        )
        // The clear action is the real trailing IconButton, and it clears the
        // field: a control that visibly does nothing reads as broken, and the
        // shared accessibility guard rejects it.
        assertTrue(
            "the clear action must be an IconButton",
            scene.contains("IconButton(onClick = { typed = \"\" })")
        )
        assertFalse(
            "no control in the scene may be a no-op IconButton",
            scene.contains("IconButton(onClick = {})")
        )
        // A hit found only in the back carries the real snippet line, with the
        // real label helper, and a flashcard row carries the flashcard label.
        assertTrue(
            "the snippet row must use the real label helper",
            scene.contains("backSnippetLabelRes(")
        )
        assertTrue(
            "the flashcard row must carry the real flashcard label",
            scene.contains("R.string.r2_flashcard_label")
        )
        // The live count comes from the real plural, so the demo cannot drift
        // into an invented "1 result".
        assertTrue(
            "the count line must use the real result-count plural",
            scene.contains("R.plurals.search_result_count")
        )
        assertFalse(
            "the scene must not invent its own count copy",
            scene.contains("R.string.demo_match_in_fields_result")
        )
        // Each hit is drawn for the field it matched in, so unticking a field
        // removes that row rather than relabelling it — and only once the
        // debounced request has committed that tick set.
        assertTrue(
            "a hit must appear only when its own field is committed",
            scene.contains("DEMO_HITS.filter { it.kind in committed }")
        )
        assertFalse(
            "hits must not follow the raw chip ticks at once",
            scene.contains("DEMO_HITS.filter { it.kind in selected }")
        )
    }

    @Test
    fun theSceneEndsOnAClearAllSixFrame() {
        val scene = source()
        // The parked/explanatory frame is clear: all fields selected (the
        // state the script reaches via "All six", distinct from the fresh
        // MatchField.Default it starts from) and the finger hidden.
        assertTrue(
            "final frame must restore the All-six selection",
            scene.contains("selected = MatchField.All")
        )
        assertTrue(
            "final frame must hide the finger",
            scene.contains("finger.hide()")
        )
    }

    @Test
    fun chipTapsDebounceWithTheRealSearchingLine() {
        val scene = source()
        val script = scene.substringAfter("script = {").substringBefore("Box(modifier")
        // Real Search debounces the whole request by 300 ms and shows
        // "Searching…" meanwhile: each tap sets the chips at once, marks the
        // search debouncing, waits delay(300), and only then commits.
        assertTrue(
            "the scene must show the real searching line while debouncing",
            scene.contains("R.string.searching")
        )
        assertTrue(
            "each tap must mark the search debouncing before committing",
            script.contains("searching = true") &&
                script.indexOf("searching = true") <
                    script.indexOf("committed = MatchField.All")
        )
        assertTrue(
            "the commit must wait out the 300 ms debounce",
            script.contains("delay(300)")
        )
        assertTrue(
            "the results must render the searching line in place of the hits",
            scene.contains("if (searching)")
        )
    }

    @Test
    fun theAnswerSnippetIsTheRealSixtyCharacterWindow() {
        // QuestionSearch.backSnippet returns at most 60 characters around the
        // match with ellipses at the cut ends, never the whole back. The demo
        // string stores that window (60 chars + the trailing ellipsis) in
        // both locales, around the searched term.
        val en = File("src/main/res/values/strings_demo_match_in_fields.xml").readText()
        val hi = File("src/main/res/values-hi/strings_demo_match_in_fields_hi.xml").readText()
        val enAnswer = Regex("""name="demo_match_in_fields_flashcard_answer">([^<]*)<""")
            .find(en)?.groupValues?.get(1).orEmpty()
        val hiAnswer = Regex("""name="demo_match_in_fields_flashcard_answer">([^<]*)<""")
            .find(hi)?.groupValues?.get(1).orEmpty()
        assertTrue(
            "the stored English snippet must be the 60-char window plus ellipsis",
            enAnswer.length <= 61 && enAnswer.endsWith("…") &&
                enAnswer.contains("states-of-matter")
        )
        assertTrue(
            "the stored Hindi snippet must be the same window, not the whole back",
            hiAnswer.length <= 62 && hiAnswer.endsWith("…") &&
                hiAnswer.contains("states-of-matter")
        )
        assertFalse(
            "the stored snippet must not be the whole back text",
            enAnswer.contains("liquid phase.")
        )
    }

    @Test
    fun theDemoStringsHaveOneToOneEnHiKeyParity() {
        val en = stringNames("src/main/res/values/strings_demo_match_in_fields.xml")
        val hi = stringNames("src/main/res/values-hi/strings_demo_match_in_fields_hi.xml")
        val expected = setOf(
            "demo_match_in_fields_title",
            "demo_match_in_fields_body",
            "demo_match_in_fields_demo_description",
            "demo_match_in_fields_query",
            "demo_match_in_fields_card_question",
            "demo_match_in_fields_flashcard_answer",
            "demo_match_in_fields_flashcard_question",
            "demo_match_in_fields_paper"
        )
        assertEquals("English demo strings must match the expected key set", expected, en)
        assertEquals("Hindi demo strings must mirror the English keys one-for-one", en, hi)
    }
}
