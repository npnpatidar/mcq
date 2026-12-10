package com.mcqapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Parity guards for the category-scope what's-new demo.
 *
 * The scene redraws the Browse category filter out of its own composables, and
 * nothing structural pins that redraw to what actually ships. These read the
 * source and anchor on the stable string names the real Browse screen uses, plus
 * the en/hi key parity for the demo's own strings.
 */
class WhatsNewCategoryScopeDemoParityTest {

    private fun source(name: String): String =
        File("src/main/java/com/mcqapp/ui/settings/whatsnew/$name").readText()

    private fun stringKeys(path: String): Set<String> =
        Regex("""<string name="([^"]+)"""")
            .findAll(File(path).readText())
            .map { it.groupValues[1] }
            .toSet()

    @Test
    fun theSceneUsesTheRealBrowseCategoryLabels() {
        val scene = source("CategoryScopeDemo.kt")
        // The real Browse category filter uses these labels.
        assertTrue(
            "the scene must use the real Category label",
            scene.contains("R.string.category")
        )
        assertTrue(
            "the scene must use the real All categories label",
            scene.contains("R.string.all_categories")
        )
        // The search field label matches the real Browse search field.
        assertTrue(
            "the scene must use the real Browse search label",
            scene.contains("R.string.search_text_tags_options")
        )
        // The top bar actions match the real Browse screen.
        assertTrue(
            "the scene must use the real Duplicates action label",
            scene.contains("R.string.duplicates_title")
        )
        assertTrue(
            "the scene must use the real Select action label",
            scene.contains("R.string.select")
        )
    }

    @Test
    fun topBarIsIconOnlyLikeRealBrowse() {
        val scene = source("CategoryScopeDemo.kt")
        // Real Browse: Add, Duplicates and Select are icon-only buttons.
        assertTrue(
            "the scene must show the real Add icon",
            scene.contains("Icons.Default.Add")
        )
        assertTrue(
            "the scene must show the real Duplicates icon",
            scene.contains("Icons.Default.CopyAll")
        )
        assertTrue(
            "the scene must show the real Select icon",
            scene.contains("Icons.Default.Checklist")
        )
        // No visible text for Duplicates or Select: the labels survive only as
        // the icons' content descriptions for TalkBack.
        assertFalse(
            "Duplicates must not be a visible text label",
            scene.contains("text = stringResource(R.string.duplicates_title)")
        )
        assertFalse(
            "Select must not be a visible text label",
            scene.contains("text = stringResource(R.string.select)")
        )
        assertTrue(
            "Duplicates label must remain as a content description",
            scene.contains("contentDescription = stringResource(R.string.duplicates_title)")
        )
        assertTrue(
            "Select label must remain as a content description",
            scene.contains("contentDescription = stringResource(R.string.select)")
        )
    }

    @Test
    fun filterAreaMirrorsRealBrowseOrder() {
        val scene = source("CategoryScopeDemo.kt")
        // Inside the collapsible filter area the real order is: match-in chips,
        // then the card filters, then the tag strip, then the category scope.
        val matchInIndex = scene.indexOf("MatchInFilterChips(")
        val cardFilterIndex = scene.indexOf("R.string.r2_browse_filter_no_explanation")
        val tagStripIndex = scene.indexOf("R.string.r2_browse_tag_all")
        val categoryScopeIndex = scene.indexOf("demoTarget(targets, TARGET_SCOPE_CONTROL)")
        assertTrue("scene must show the match-in chips", matchInIndex >= 0)
        assertTrue("scene must show the card filters", cardFilterIndex >= 0)
        assertTrue("scene must show the tag strip", tagStripIndex >= 0)
        assertTrue("scene must show the category scope", categoryScopeIndex >= 0)
        assertTrue(
            "match-in chips must sit above the card filters",
            matchInIndex < cardFilterIndex
        )
        assertTrue(
            "the tag strip must sit above the category scope",
            cardFilterIndex < tagStripIndex && tagStripIndex < categoryScopeIndex
        )
        // The match-in row is the shared control at its fresh-search default,
        // with no leading "Match in" label.
        assertTrue(
            "the scene must use the real match-in default",
            scene.contains("MatchField.Default")
        )
        assertFalse(
            "the scene must not show a Match in label",
            scene.contains("R.string.search_match_in")
        )
        // Card filters are multi-select OR in real Browse. The behaviour is
        // pinned, not the prose: the strip keeps the real keys in the real
        // order at Browse's starting state (All ticked, the rest unticked) and
        // scrolls instead of wrapping.
        val chipRow = scene.substringAfter("// Card filter chips")
            .substringBefore("// The tag strip")
        assertTrue(
            "the card filter strip must keep the real keys in order",
            chipRow.contains("R.string.r2_browse_filter_all") &&
                chipRow.contains("R.string.r2_browse_filter_no_answer") &&
                chipRow.contains("R.string.r2_browse_filter_no_explanation") &&
                chipRow.contains("R.string.uncategorized")
        )
        assertEquals(
            "only All is ticked at Browse's starting state",
            1,
            chipRow.split("selected = true").size - 1
        )
        assertTrue(
            "the card filter strip must scroll rather than wrap",
            chipRow.contains("horizontalScroll")
        )
        assertTrue(
            "the scene must use the real No answer key chip",
            scene.contains("R.string.r2_browse_filter_no_answer")
        )
        // The tag strip uses the real All tags chip and tag-chip format with
        // the demo's own sample tag.
        assertTrue(
            "the scene must use the real tag chip format",
            scene.contains("R.string.r2_browse_tag_chip")
        )
        assertTrue(
            "the scene must label its sample tag",
            scene.contains("R.string.demo_category_scope_tag_important")
        )
    }

    @Test
    fun theScopeMenuIsAnchoredToTheControlWithNoTitleRow() {
        val scene = source("CategoryScopeDemo.kt")
        // The menu hangs under the control it opened from, measured rather
        // than placed by a guessed offset: a longer Hindi label or a larger
        // text size moves the control and must move the menu with it.
        assertFalse(
            "the menu must not be placed by a hardcoded dp offset",
            scene.contains("top = 292.dp")
        )
        assertTrue(
            "the scene must measure the control's bounds",
            scene.contains("controlBounds")
        )
        assertTrue(
            "the menu must be placed from the control's measured bounds",
            scene.contains("controlBounds.bottom - rootBounds.top")
        )
        // The real exposed dropdown menu carries no title row of its own.
        assertFalse(
            "the scope menu must not add a title row",
            scene.contains("R.string.demo_category_scope_sheet_title")
        )
        assertFalse(
            "the scene must not keep a dead sheet-title string",
            File("src/main/res/values/strings_demo_category_scope.xml").readText()
                .contains("demo_category_scope_sheet_title")
        )
        // The menu is the real popup menu: height-bounded to the space
        // below the control, with its rows scrolling inside that bound in
        // their own DemoScroll viewport (the real popup scrolls internally).
        assertTrue(
            "the menu rows must scroll in a bounded DemoScroll viewport",
            scene.contains("val menuScroll = remember { DemoScroll() }") &&
                scene.contains(".viewport(scroll)")
        )
        assertTrue(
            "the menu height must stay bounded to the space below the control",
            scene.contains("heightIn(") && scene.contains("maxMenuHeightPx")
        )
        // The fixed stage draws at scale 1: no dead scale arithmetic may
        // survive in the menu placement.
        assertFalse(
            "the menu placement must not divide by a root scale",
            scene.contains("rootWidth") || scene.contains("/ scale")
        )
        // Menu rows are plain dropdown items: labelSmall text, depth-prefixed
        // with the real separator, and no selected highlight or weight.
        val option = scene.substringAfter("private fun ScopeOption(")
        assertTrue(
            "menu rows must use labelSmall text",
            option.contains("MaterialTheme.typography.labelSmall")
        )
        assertTrue(
            "menu rows must depth-prefix their titles like the real menu",
            option.contains("R.string.label).repeat(depth)")
        )
        assertFalse(
            "menu rows must not draw a selected highlight",
            option.contains("secondaryContainer") || option.contains("FontWeight.SemiBold")
        )
        // The scope field is Browse's menu-anchored exposed dropdown, with the
        // real trailing icon.
        assertTrue(
            "the scope field must be an ExposedDropdownMenuBox",
            scene.contains("ExposedDropdownMenuBox(")
        )
        assertTrue(
            "the scope field must use the real trailing icon",
            scene.contains("ExposedDropdownMenuDefaults.TrailingIcon")
        )
        assertTrue(
            "the scope field must be menu-anchored",
            scene.contains("ExposedDropdownMenuAnchorType.PrimaryNotEditable")
        )
    }

    @Test
    fun theQuestionRowsDrawTheRealCardParts() {
        val scene = source("CategoryScopeDemo.kt")
        val row = scene.substringAfter("private fun QuestionRow(")
        // The stem part of the card: everything above the options.
        val stem = row.substringBefore("if (full)")
        // No invented stem-row icons: the real Browse card puts neither a
        // bookmark nor an overflow icon beside the stem.
        assertFalse(
            "the question row must not draw a stem bookmark icon",
            stem.contains("Icons.Default.BookmarkBorder")
        )
        assertFalse(
            "the question row must not draw a stem overflow icon",
            stem.contains("Icons.Default.MoreVert")
        )
        assertFalse(
            "the scene must not import an overflow icon for the rows",
            scene.contains("import androidx.compose.material.icons.filled.MoreVert")
        )
        // The category title sits at the top left of the card, in tertiary,
        // above the index row — not tucked under the stem at the bottom.
        val tertiaryToken = "MaterialTheme.colorScheme.tertiary"
        assertTrue(
            "the category title must be tertiary and labelSmall",
            stem.contains(tertiaryToken) &&
                stem.contains("MaterialTheme.typography.labelSmall")
        )
        assertFalse(
            "the category label must not sit at the bottom of the card",
            row.contains("Arrangement.End")
        )
        // The full card draws the option text and the six row actions.
        assertTrue(
            "the full row must draw its options",
            scene.contains("ROW_OPTIONS")
        )
        assertTrue(
            "the options must use the app's verdict colour",
            row.contains("verdictColors().correctBorder")
        )
        assertTrue(
            "the full row must draw Browse's six row actions",
            row.contains("R.string.move_up") &&
                row.contains("R.string.move_down") &&
                row.contains("R.string.browse_move_to_position") &&
                row.contains("R.string.delete_question")
        )
        // The full card draws its explanation under the lightbulb.
        assertTrue(
            "the full row must draw the explanation",
            row.contains("Icons.Default.Lightbulb") &&
                row.contains("R.string.demo_category_scope_explanation")
        )
        // The card pads 16 dp and uses the real card surface.
        assertTrue(
            "the card must use Browse's own 16 dp padding",
            row.contains("Modifier.padding(16.dp)")
        )
        assertFalse(
            "the card must not pin its own container colour",
            row.contains("surfaceContainerLow")
        )
    }

    @Test
    fun theListDrawsTheBulkBookmarkActionAndAtMostThreeRows() {
        val scene = source("CategoryScopeDemo.kt")
        // Browse keeps the bulk action above the sticky search row (between
        // the top bar and the search field), not below the filter panel.
        assertTrue(
            "the scene must draw the shared bulk bookmark action",
            scene.contains("MatchInBulkBookmarkActions(")
        )
        val bulk = scene.indexOf("MatchInBulkBookmarkActions(")
        val rows = scene.indexOf("items.forEachIndexed")
        assertTrue(
            "the bulk action must sit above the question rows",
            bulk in 0 until rows
        )
        assertTrue(
            "the bulk action must sit above the search/filter header",
            bulk < scene.indexOf("BrowseFilterHeader(")
        )
        // The unfiltered frame shows three rows, not four: four full rows
        // pushed the scene below the readable size on a short stage.
        val unfiltered = scene.substringAfter("if (selectedCategoryRes == null) {")
            .substringBefore("} else {")
        assertTrue("the unfiltered frame must list rows", unfiltered.contains("demo_category_scope_q"))
        assertEquals(
            "the unfiltered frame must show exactly three rows",
            3,
            Regex("""demo_category_scope_q\d""").findAll(unfiltered).count()
        )
    }

    @Test
    fun theSceneTargetsTheScopeControlAndChemistryChoice() {
        val scene = source("CategoryScopeDemo.kt")
        assertTrue(
            "scope control must be a demo target",
            scene.contains("demoTarget(targets, TARGET_SCOPE_CONTROL)")
        )
        assertTrue(
            "Chemistry choice must be a demo target",
            scene.contains("demoTarget(targets, TARGET_CHEMISTRY)")
        )
        assertTrue("scene must declare a final frame", scene.contains("finalFrame"))
    }

    @Test
    fun scriptStartsOnMainBrowseScreenThenFilters() {
        val scene = source("CategoryScopeDemo.kt")
        // The loop resets to the unfiltered main Browse screen (no popup open).
        val script = scene.substringAfter("script = {", "").substringBefore("finalFrame")
        assertTrue("script must reset to closed menu", script.contains("menuOpen = false"))
        assertTrue(
            "script must start unfiltered (All categories)",
            script.contains("selectedCategoryRes = null")
        )
        // The panel starts collapsed (real Browse seeds it so) and the
        // script's first tap is the filter toggle beside the search field.
        assertTrue(
            "the panel must start collapsed",
            scene.contains("var filtersExpanded by remember { mutableStateOf(false) }")
        )
        val toggleIndex = script.indexOf("targets.center(TARGET_FILTER)")
        assertTrue("script must tap the filter toggle first", toggleIndex >= 0)
        assertTrue(
            "the toggle tap must expand the panel",
            script.indexOf("filtersExpanded = true") > toggleIndex
        )
        assertTrue(
            "the toggle tap must precede opening the scope menu",
            toggleIndex < script.indexOf("menuOpen = true")
        )
        // Then it opens the menu and picks Chemistry.
        val openIndex = script.indexOf("menuOpen = true")
        val pickIndex = script.indexOf("selectedCategoryRes = R.string.demo_category_scope_category_chemistry")
        assertTrue("script must open the category menu", openIndex >= 0)
        assertTrue("script must pick Chemistry", pickIndex >= 0)
        assertTrue("Chemistry must be picked after the menu opens", pickIndex > openIndex)
    }

    @Test
    fun filteredEndStateShowsOnlyChemistryQuestions() {
        val scene = source("CategoryScopeDemo.kt")
        // Final frame parks on Chemistry so the filtered result is visible.
        assertTrue(
            "final frame must select Chemistry",
            scene.contains("selectedCategoryRes = R.string.demo_category_scope_category_chemistry")
        )
        // The filtered (else) branch lists only the Chemistry questions; the
        // non-Chemistry q1 appears only in the unfiltered branch.
        val filteredBranch = scene.substringAfter("} else {", "").substringBefore("}")
        assertTrue("filtered branch must include q2", filteredBranch.contains("demo_category_scope_q2"))
        assertTrue("filtered branch must include q3", filteredBranch.contains("demo_category_scope_q3"))
        assertTrue("filtered branch must not include the non-Chemistry q1", !filteredBranch.contains("demo_category_scope_q1"))
        assertTrue(
            "filtered branch must label results as Chemistry",
            filteredBranch.contains("demo_category_scope_category_chemistry")
        )
    }

    @Test
    fun thePanelAndMenuScrollBeforeTheirTaps() {
        val scene = source("CategoryScopeDemo.kt")
        // The panel and list share a DemoScroll viewport under the fixed
        // search row; the script scrolls to the scope control before
        // opening its menu, to Chemistry inside the menu before picking it,
        // and to the filtered first row before holding on it.
        assertTrue(
            "the scene must own DemoScrolls for the panel/list and the menu",
            scene.contains("val scroll = remember { DemoScroll() }") &&
                scene.contains("val menuScroll = remember { DemoScroll() }")
        )
        val script = scene.substringAfter("script = {")
        val scopeScroll = script.indexOf("scroll.scrollToTarget(targets, TARGET_SCOPE_CONTROL)")
        val chemistryScroll = script.indexOf("menuScroll.scrollToTarget(targets, TARGET_CHEMISTRY)")
        val firstRowScroll = script.indexOf("scroll.scrollToTarget(targets, TARGET_FIRST_ROW)")
        assertTrue(
            "the script must scroll to the scope control before opening the menu",
            scopeScroll >= 0 &&
                script.indexOf("targets.center(TARGET_SCOPE_CONTROL)", scopeScroll) > scopeScroll
        )
        assertTrue(
            "the script must scroll to Chemistry before tapping it",
            chemistryScroll >= 0 &&
                script.indexOf("targets.center(TARGET_CHEMISTRY)", chemistryScroll) > chemistryScroll
        )
        assertTrue(
            "the script must scroll to the filtered first row at the end",
            firstRowScroll > chemistryScroll
        )
    }

    @Test
    fun demoStringsHaveEnglishHindiParity() {
        val en = stringKeys("src/main/res/values/strings_demo_category_scope.xml")
        val hi = stringKeys("src/main/res/values-hi/strings_demo_category_scope_hi.xml")
        assertEquals("en/hi demo_category_scope key sets must match", en, hi)
        assertFalse(
            "the removed sheet-title string must not come back",
            en.contains("demo_category_scope_sheet_title")
        )
        assertTrue("expected demo_category_scope title", en.contains("demo_category_scope_title"))
        assertTrue("expected demo_category_scope body", en.contains("demo_category_scope_body"))
        assertTrue(
            "expected demo_category_scope description",
            en.contains("demo_category_scope_demo_description")
        )
        assertTrue(
            "expected demo_category_scope Chemistry sample",
            en.contains("demo_category_scope_category_chemistry")
        )
        assertTrue(
            "expected demo_category_scope sample tag",
            en.contains("demo_category_scope_tag_important")
        )
        assertTrue(
            "expected demo_category_scope explanation",
            en.contains("demo_category_scope_explanation")
        )
    }
}
