package com.mcqapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.activity.ComponentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestinationBuilder
import androidx.navigation.NavOptions
import androidx.navigation.Navigator
import androidx.navigation.createGraph
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.data.local.TagCount
import com.mcqapp.data.local.TagPaperCount
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.TagNormalizer
import com.mcqapp.ui.navigation.BROWSE_ROUTE_TEMPLATE
import com.mcqapp.ui.navigation.McqNavHost
import com.mcqapp.ui.navigation.STUDY_ROUTE_TEMPLATE
import com.mcqapp.ui.navigation.TAGS_ROUTE
import com.mcqapp.ui.navigation.TEST_ROUTE_TEMPLATE
import com.mcqapp.ui.navigation.browseRouteArguments
import com.mcqapp.ui.navigation.studyRouteArguments
import com.mcqapp.ui.navigation.testRouteArguments
import com.mcqapp.ui.tags.TagsCensus
import com.mcqapp.ui.tags.TagsScreen
import com.mcqapp.ui.tags.TagsViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Tags screen's drawer entry, all-papers census, paper sheet and row
 * actions on the CI emulator. The census itself opens real SQLite, so this
 * class is CI/x86_64 only; the route shapes are also pinned by pure-JVM tests.
 */
@RunWith(AndroidJUnit4::class)
class TagsScreenUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    private val paperId = "uitest-tags-paper"
    private val paperTitle = "Tags UI Paper"
    private val categoryId = "uitest-tags-cat"
    private val secondPaperId = "uitest-tags-paper-2"
    private val secondPaperTitle = "Tags UI Paper 2"
    private val secondCategoryId = "uitest-tags-cat-2"
    private val flashPaperId = "uitest-tags-flash-paper"
    private val flashPaperTitle = "Tags UI Flashcards"
    private val flashCategoryId = "uitest-tags-flash-cat"
    private val tag = "UI Tag"
    private val folded = TagNormalizer.fold(tag)
    private val questionId = "uitest-tags-q1"
    private val secondQuestionId = "uitest-tags-q2"
    private val flashTag = "UI Flash Only"
    private val flashFolded = TagNormalizer.fold(flashTag)
    private val flashQuestionId = "uitest-tags-flash-1"

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(paperId, paperTitle, categoryId, "Tags UI Category")
        repository.ensurePaperAndCategory(
            secondPaperId, secondPaperTitle, secondCategoryId, "Tags UI Category 2"
        )
        repository.ensurePaperAndCategory(
            flashPaperId, flashPaperTitle, flashCategoryId, "Tags UI Flash Category"
        )
        repository.saveQuestion(mcq(questionId, categoryId, listOf(tag)))
        repository.saveQuestion(mcq(secondQuestionId, secondCategoryId, listOf(tag)))
        repository.saveQuestion(
            Question(
                id = flashQuestionId,
                categoryId = flashCategoryId,
                text = "Flashcard front",
                options = emptyList(),
                correctOptionIds = emptySet(),
                explanation = "Flashcard back",
                tags = listOf(flashTag)
            )
        )
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper(paperId)
        repository.deletePaper(secondPaperId)
        repository.deletePaper(flashPaperId)
    }

    private fun mcq(id: String, categoryId: String, tags: List<String>) = Question(
        id = id,
        categoryId = categoryId,
        text = "Tags UI question?",
        options = listOf(
            QuestionOption("$id-a", "Alpha"),
            QuestionOption("$id-b", "Beta")
        ),
        correctOptionIds = setOf("$id-a"),
        tags = tags
    )

    private fun waitForTag(tagName: String) = compose.waitUntil(30_000) {
        compose.onAllNodesWithTag(tagName).fetchSemanticsNodes().isNotEmpty()
    }

    private fun scrollToPaperRow(paper: String) {
        compose.onNodeWithTag("tags-paper-list")
            .performScrollToNode(hasTestTag("tags-paper-row-$paper"))
    }

    private fun assertRowHas(paper: String, label: String) {
        compose.onNodeWithTag("tags-paper-row-$paper").onChildren()
            .filter(hasText(label))
            .assertCountEquals(1)
    }

    @Test
    fun theDrawerOpensAnAllPapersCensusWithTheSeededTagAndItsPaperSheet() {
        compose.setContent { McqNavHost(repository = repository) }
        compose.onNodeWithContentDescription(app.getString(R.string.open_menu)).performClick()
        compose.onNodeWithTag("drawer-list")
            .performScrollToNode(hasText(app.getString(R.string.tags_screen_title)))
        compose.onAllNodesWithText(app.getString(R.string.tags_screen_title))[0].performClick()

        waitForTag("tags-row-$folded")
        // Both MCQs carry this tag, so the census row totals two questions.
        compose.onNodeWithTag("tags-row-$folded").assertIsDisplayed()
        // The row is clickable, so its Text children are merged into the tagged
        // node in the merged tree: onChildren() cannot see the count. Match the
        // count in the unmerged tree while still requiring it to be a descendant
        // of this exact row, so a wrong count or a missing row fails.
        val twoQuestionCount = app.resources.getQuantityString(R.plurals.tags_screen_count, 2, 2)
        compose.onNode(
            hasTestTag("tags-row-$folded") and hasAnyDescendant(hasText(twoQuestionCount)),
            useUnmergedTree = true
        ).assertIsDisplayed()
        compose.onNodeWithTag("tags-list")
            .performScrollToNode(hasTestTag("tags-row-$flashFolded"))
        compose.onNodeWithTag("tags-row-$flashFolded").assertIsDisplayed()

        compose.onNodeWithTag("tags-row-$folded").performClick()
        waitForTag("tags-sheet-title")
        waitForTag("tags-paper-row-$paperId")
        compose.onNodeWithText(app.getString(R.string.tags_screen_papers_title, tag)).assertIsDisplayed()
        compose.onNodeWithTag("tags-paper-row-$paperId").onChildren()
            .filter(hasText(app.resources.getQuantityString(R.plurals.tags_screen_count, 1, 1)))
            .assertCountEquals(1)
        assertRowHas(paperId, app.getString(R.string.tags_screen_study))
        assertRowHas(paperId, app.getString(R.string.tags_screen_test))
        assertRowHas(paperId, app.getString(R.string.tags_screen_browse))
    }

    /** One recorded action: Navigation has already decoded every argument. */
    private data class RecordedAction(
        val pattern: String,
        val paperId: String?,
        val tag: String?,
        val type: String?,
        val count: Int?
    )

    /**
     * Same seam as StatsActionUiTest: navigation-runtime 2.10 makes navigate()
     * final, so a Navigator records the push without pushing an entry (which
     * would otherwise reach teardown at INITIALIZED).
     */
    @Navigator.Name("tags-action-recorder")
    private class RecordingNavigator(
        private val onAction: (RecordedAction) -> Unit
    ) : Navigator<NavDestination>() {
        override fun createDestination(): NavDestination = NavDestination("tags-action-recorder")

        override fun navigate(
            entries: List<NavBackStackEntry>,
            navOptions: NavOptions?,
            navigatorExtras: Navigator.Extras?
        ) {
            entries.forEach { entry ->
                val pattern = entry.destination.route ?: return@forEach
                if (!pattern.startsWith("study/") && !pattern.startsWith("test?") &&
                    !pattern.startsWith("browse/")
                ) return@forEach
                val args = entry.arguments
                onAction(
                    RecordedAction(
                        pattern = pattern,
                        paperId = args?.getString("paperId"),
                        tag = args?.getString("tag")?.ifEmpty { null }
                            ?: args?.getString("variant")?.ifEmpty { null },
                        type = args?.getString("type")?.ifEmpty { null },
                        count = if (args?.containsKey("count") == true) args.getInt("count") else null
                    )
                )
            }
        }
    }

    private val recorded = mutableListOf<RecordedAction>()

    /**
     * Hosts TagsScreen on a bare controller inside a small-phone viewport and
     * records every row action. Route templates and arguments are the app's
     * own, not a parallel copy in this harness.
     */
    private fun hostWithRecordingNav(injected: TagsViewModel? = null) {
        hostScreen(injected)
        waitForTag("tags-row-$folded")
    }

    /**
     * Hosts the screen without waiting for a census row: a test whose census
     * fails has no row to wait for, so it waits on its own error text.
     */
    private fun hostScreen(injected: TagsViewModel?) {
        recorded.clear()
        val nav = NavController(app)
        val recorder = RecordingNavigator { recorded += it }
        nav.navigatorProvider.addNavigator(recorder)
        val graph = nav.createGraph(startDestination = TAGS_ROUTE) {
            destination(NavDestinationBuilder(recorder, TAGS_ROUTE))
            destination(
                NavDestinationBuilder(recorder, STUDY_ROUTE_TEMPLATE).apply {
                    studyRouteArguments().forEach { argument(it.name, it.argument) }
                }
            )
            destination(
                NavDestinationBuilder(recorder, TEST_ROUTE_TEMPLATE).apply {
                    testRouteArguments().forEach { argument(it.name, it.argument) }
                }
            )
            destination(
                NavDestinationBuilder(recorder, BROWSE_ROUTE_TEMPLATE).apply {
                    browseRouteArguments().forEach { argument(it.name, it.argument) }
                }
            )
        }
        nav.setGraph(graph, null)
        compose.setContent {
            MaterialTheme {
                // A small phone, independent of the test device's screen.
                Box(Modifier.requiredSize(320.dp, 480.dp)) {
                    TagsScreen(
                        repository = repository,
                        navController = nav,
                        viewModel = injected ?: viewModel()
                    )
                }
            }
        }
    }

    private fun openSheetAndTap(tagRow: String, paper: String, actionTag: String) {
        val before = recorded.size
        compose.onNodeWithTag(tagRow).performClick()
        waitForTag("tags-paper-list")
        scrollToPaperRow(paper)
        compose.onNodeWithTag(actionTag).performClick()
        compose.waitUntil(20_000) { recorded.size > before }
    }

    @Test
    fun eachPaperRowActionNavigatesToItsOwnScopedRoute() {
        hostWithRecordingNav()

        // Every tap is on the SECOND paper's row: a selector that ignored the
        // tapped paper and reused the first seeded one would fail these.
        openSheetAndTap("tags-row-$folded", secondPaperId, "tags-study-$secondPaperId")
        openSheetAndTap("tags-row-$folded", secondPaperId, "tags-test-$secondPaperId")
        openSheetAndTap("tags-row-$folded", secondPaperId, "tags-browse-$secondPaperId")

        assertEquals(3, recorded.size)
        val study = recorded[0]
        val test = recorded[1]
        val browse = recorded[2]
        assertTrue(study.pattern, study.pattern.startsWith("study/{paperId}"))
        assertEquals(secondPaperId, study.paperId)
        assertEquals(folded, study.tag)

        assertTrue(test.pattern, test.pattern.startsWith("test?paperId"))
        assertEquals(secondPaperId, test.paperId)
        assertEquals("TAG", test.type)
        assertEquals(folded, test.tag)
        assertTrue("a type=TAG route needs a startable count", (test.count ?: 0) > 0)

        assertTrue(browse.pattern, browse.pattern.startsWith("browse/{paperId}"))
        assertEquals(secondPaperId, browse.paperId)
        assertEquals(folded, browse.tag)
    }

    @Test
    fun aFlashcardOnlyTagRowOffersStudyAndBrowseButNoTest() {
        hostWithRecordingNav()

        openSheetAndTap(
            "tags-row-$flashFolded", flashPaperId, "tags-study-$flashPaperId"
        )
        compose.onNodeWithTag("tags-row-$flashFolded").performClick()
        waitForTag("tags-paper-row-$flashPaperId")

        compose.onNodeWithTag("tags-test-$flashPaperId").assertIsNotEnabled()
        compose.onNodeWithTag("tags-test-reason-$flashPaperId")
            .assertIsDisplayed()
            .assertTextEquals(app.getString(R.string.tags_screen_test_flashcards_only))
        compose.onNodeWithTag("tags-study-$flashPaperId").assertIsDisplayed()
        compose.onNodeWithTag("tags-browse-$flashPaperId").assertIsDisplayed()
        assertEquals(1, recorded.size)
        assertEquals(flashPaperId, recorded[0].paperId)
    }

    @Test
    fun aFailedBreakdownShowsASheetErrorNotNoPapersAndRetryRecovers() {
        var fail = true
        val injected = TagsViewModel(
            app,
            loadCensus = { TagsCensus(true, listOf(TagCount(tag, folded, 2))) },
            loadBreakdown = { _ ->
                if (fail) throw IllegalStateException("simulated sheet failure")
                listOf(TagPaperCount(paperId, paperTitle, 2, 2))
            },
            censusError = app.getString(R.string.tags_screen_load_error),
            sheetLoadError = app.getString(R.string.tags_screen_sheet_load_error)
        )
        hostWithRecordingNav(injected)

        compose.onNodeWithTag("tags-row-$folded").performClick()
        waitForTag("tags-sheet-error")
        compose.onNodeWithText(app.getString(R.string.tags_screen_sheet_load_error))
            .assertIsDisplayed()
        // The regression: an empty breakdown with a sheet error must not also
        // render the "no papers" claim behind the error.
        compose.onNodeWithTag("tags-sheet-empty").assertDoesNotExist()
        compose.onNodeWithText(app.getString(R.string.tags_screen_no_papers)).assertDoesNotExist()

        fail = false
        compose.onNodeWithTag("tags-sheet-retry").performClick()
        waitForTag("tags-paper-row-$paperId")
        compose.onNodeWithTag("tags-sheet-error").assertDoesNotExist()
        compose.onNodeWithTag("tags-paper-row-$paperId").assertIsDisplayed()
    }

    /**
     * The census row's spoken action, and the disabled Test button's reason.
     * A clickable Card merges into a button that otherwise announces nothing
     * beyond the tag and its count, and a disabled Material button announces
     * only "disabled" — both carry the sentence they need in their own
     * semantics now, the same pattern Search's result rows use.
     */
    @Test
    fun theCensusRowAndItsDisabledTestCarryTheirSemantics() {
        hostWithRecordingNav()

        val openLabel = app.getString(R.string.tags_screen_open_tag, tag)
        compose.onNodeWithTag("tags-row-$folded").assert(
            SemanticsMatcher("the row's spoken action names the tag") { node ->
                node.config.getOrNull(SemanticsActions.OnClick)?.label == openLabel
            }
        )

        compose.onNodeWithTag("tags-row-$flashFolded").performClick()
        waitForTag("tags-paper-row-$flashPaperId")
        val reason = app.getString(R.string.tags_screen_test_flashcards_only)
        compose.onNodeWithTag("tags-test-$flashPaperId")
            .assertIsNotEnabled()
            .assert(
                SemanticsMatcher("the disabled Test names its reason") { node ->
                    node.config.getOrNull(SemanticsProperties.StateDescription) == reason
                }
            )
    }

    /** A failed breakdown announces politely, the Search status-line pattern. */
    @Test
    fun theSheetErrorIsAPoliteLiveRegion() {
        var fail = true
        val injected = TagsViewModel(
            app,
            loadCensus = { TagsCensus(true, listOf(TagCount(tag, folded, 2))) },
            loadBreakdown = { _ ->
                if (fail) throw IllegalStateException("simulated sheet failure")
                listOf(TagPaperCount(paperId, paperTitle, 2, 2))
            },
            censusError = app.getString(R.string.tags_screen_load_error),
            sheetLoadError = app.getString(R.string.tags_screen_sheet_load_error)
        )
        hostWithRecordingNav(injected)

        compose.onNodeWithTag("tags-row-$folded").performClick()
        waitForTag("tags-sheet-error")
        compose.onNodeWithTag("tags-sheet-error").assert(
            SemanticsMatcher("the sheet error is announced politely") { node ->
                node.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite
            }
        )
    }

    /** A failed census announces politely too, over the spinner that stopped. */
    @Test
    fun theCensusErrorIsAPoliteLiveRegion() {
        val injected = TagsViewModel(
            app,
            loadCensus = { throw IllegalStateException("simulated census failure") },
            loadBreakdown = { _ -> listOf(TagPaperCount(paperId, paperTitle, 2, 2)) },
            censusError = app.getString(R.string.tags_screen_load_error),
            sheetLoadError = app.getString(R.string.tags_screen_sheet_load_error)
        )
        // No census row arrives when the load fails, so the host does not wait
        // for one; the error text is the signal that the screen settled.
        hostScreen(injected)
        val errorText = app.getString(R.string.tags_screen_load_error)
        compose.waitUntil(30_000) {
            compose.onAllNodesWithText(errorText).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onAllNodesWithText(errorText)[0].assert(
            SemanticsMatcher("the census error is announced politely") { node ->
                node.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite
            }
        )
    }
}
