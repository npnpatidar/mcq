package com.mcqapp

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestinationBuilder
import androidx.navigation.NavOptions
import androidx.navigation.NavType
import androidx.navigation.Navigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.createGraph
import androidx.navigation.navArgument
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcqapp.domain.Question
import com.mcqapp.domain.QuestionOption
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.ui.stats.StatsScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Shared by the recording navigator and its fake destination. */
private const val STATS_RECORDER_NAME = "stats-action-recorder"

/**
 * G01: a Statistics finding leads somewhere. The stub Study/Test destinations
 * print the exact route arguments; a tap that drops the paper, category or tag
 * fails here. Two cases also pop Back and check that Statistics is waiting;
 * the category case records the exact route on a bare NavController instead
 * (see [aCategoryBarStudyOpensThatCategory]).
 *
 * CI-only: the real repository opens SQLite (x86_64 emulator).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class StatsActionUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext() as McqApplication
    private val repository get() = app.repository

    /** Held by the test so navigation transitions can be awaited, not guessed. */
    private lateinit var navController: NavController

    /**
     * The category action navigates from a coroutine, so the test must observe
     * the controller itself: a route assertion only proves that *a* destination
     * composed, not that exactly one entry was pushed. The listener registered
     * in [host] records every Study/Test push, so a second push from that
     * coroutine fails in the test body instead of crashing LifecycleRegistry at
     * Activity teardown.
     */
    private val stepNavigations = mutableListOf<String>()

    /**
     * The exact entry pushed for the step destination. `currentBackStackEntry`
     * can still name the outgoing Stats entry while the new composable is on
     * screen, so the lifecycle waits must use this entry, not the current one.
     */
    private var stepEntry: NavBackStackEntry? = null

    private fun isStep(route: String?) =
        route?.startsWith("study/") == true || route?.startsWith("test?") == true

    /** The current entry's route, read on the UI thread like its lifecycle state. */
    private fun currentRoute(): String? {
        var route: String? = null
        compose.runOnUiThread {
            route = navController.currentBackStackEntry?.destination?.route
        }
        return route
    }

    private val paperId = "uitest-stats-action-paper"
    private val paperTitle = "Stats Action Paper"
    private val categoryId = "uitest-stats-action-cat"
    private val categoryTitle = "Stats Action Cat"
    // A second paper makes the scope selector visible, so a test can choose
    // an explicit paper before tapping a cross-paper retention bar.
    private val otherPaperId = "uitest-stats-action-other"
    private val otherPaperTitle = "Stats Action Other"
    private val otherCategoryId = "uitest-stats-action-other-cat"
    private val tag = "action-tag"
    private val questionText = "Stats action question?"

    @Before
    fun seed() = runBlocking {
        repository.ensurePaperAndCategory(paperId, paperTitle, categoryId, categoryTitle)
        repository.ensurePaperAndCategory(
            otherPaperId, otherPaperTitle, otherCategoryId, "Other Cat"
        )
        val question = Question(
            id = "uitest-stats-action-q1",
            categoryId = categoryId,
            text = questionText,
            options = listOf(
                QuestionOption("uitest-stats-action-q1-a", "Alpha"),
                QuestionOption("uitest-stats-action-q1-b", "Beta")
            ),
            correctOptionIds = setOf("uitest-stats-action-q1-a"),
            tags = listOf(tag)
        )
        repository.saveQuestion(question)
        // The first Again arrives while the card is still in learning steps:
        // that is not a lapse, and the weakest list counts only failures on a
        // graduated card. Two Good rows graduate it; the final Again is a
        // REVIEW-state lapse, so the card really appears on that list. All four
        // rows still feed the retention bars and their tag/category slices.
        repository.recordStudyReview(paperId, question.id, ReviewGrade.AGAIN, 30L)
        repository.recordStudyReview(paperId, question.id, ReviewGrade.GOOD, 30L)
        repository.recordStudyReview(paperId, question.id, ReviewGrade.GOOD, 30L)
        repository.recordStudyReview(paperId, question.id, ReviewGrade.AGAIN, 30L)
        repository.clearTestProgress()
    }

    @After
    fun cleanup() = runBlocking {
        repository.deletePaper(paperId)
        repository.deletePaper(otherPaperId)
    }

    private fun host() {
        stepEntry = null
        stepNavigations.clear()
        compose.setContent {
            MaterialTheme {
                val nav = rememberNavController().also { navController = it }
                NavHost(
                    nav,
                    startDestination = "stats",
                    // The stub has no visuals to animate. None keeps the
                    // destination lifecycle from lingering below CREATED while
                    // a transition is still playing at Activity teardown.
                    enterTransition = { EnterTransition.None },
                    exitTransition = { ExitTransition.None },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { ExitTransition.None }
                ) {
                    composable("stats") {
                        StatsScreen(repository = repository, navController = nav)
                    }
                    composable(
                        route = "study/{paperId}?categories={categories}&leechesOnly={leechesOnly}&tag={tag}&mistakes={mistakes}",
                        arguments = listOf(
                            navArgument("paperId") { type = NavType.StringType },
                            navArgument("categories") { type = NavType.StringType; defaultValue = "" },
                            navArgument("leechesOnly") { type = NavType.BoolType; defaultValue = false },
                            navArgument("tag") { type = NavType.StringType; defaultValue = "" },
                            navArgument("mistakes") { type = NavType.BoolType; defaultValue = false }
                        )
                    ) { entry ->
                        Text(
                            "STUDY_DEST paper=${entry.arguments?.getString("paperId")}" +
                                " cats=${entry.arguments?.getString("categories")}" +
                                " tag='${entry.arguments?.getString("tag")}'"
                        )
                        Button(onClick = { nav.popBackStack() }) { Text("STUB_BACK") }
                    }
                    composable(
                        route = "test?paperId={paperId}&categories={categories}&mistakes={mistakes}&drillCount={drillCount}&drillMinutes={drillMinutes}&minutes={minutes}&type={type}&count={count}&exclusion={exclusion}&breadth={breadth}&variant={variant}",
                        arguments = listOf(
                            navArgument("paperId") { type = NavType.StringType },
                            navArgument("categories") { type = NavType.StringType; defaultValue = "" },
                            navArgument("mistakes") { type = NavType.BoolType; defaultValue = false },
                            navArgument("drillCount") { type = NavType.IntType; defaultValue = 0 },
                            navArgument("drillMinutes") { type = NavType.IntType; defaultValue = 0 },
                            navArgument("minutes") { type = NavType.IntType; defaultValue = -1 },
                            navArgument("type") { type = NavType.StringType; defaultValue = "" },
                            navArgument("count") { type = NavType.IntType; defaultValue = 0 },
                            navArgument("exclusion") { type = NavType.StringType; defaultValue = "" },
                            navArgument("breadth") { type = NavType.StringType; defaultValue = "" },
                            navArgument("variant") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { entry ->
                        Text(
                            "TEST_DEST paper=${entry.arguments?.getString("paperId")}" +
                                " cats=${entry.arguments?.getString("categories")}" +
                                " count=${entry.arguments?.getInt("count")}" +
                                " type='${entry.arguments?.getString("type")}'" +
                                " variant='${entry.arguments?.getString("variant")}'"
                        )
                        Button(onClick = { nav.popBackStack() }) { Text("STUB_BACK") }
                    }
                }
            }
        }
        compose.waitUntil(60_000) {
            compose.onAllNodes(hasProgressBarRangeInfo(androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate))
                .fetchSemanticsNodes().isEmpty()
        }
        compose.runOnUiThread {
            navController.addOnDestinationChangedListener { controller, destination, _ ->
                destination.route?.let { route ->
                    if (isStep(route)) {
                        stepNavigations += route
                        // The listener fires on the pushed destination, even
                        // while currentBackStackEntry still names Stats.
                        stepEntry = controller.getBackStackEntry(destination.id)
                    }
                }
            }
        }
    }

    /**
     * The section's LazyColumn composes only the cards near the viewport. A
     * plain wait on an off-screen card times out forever — its node does not
     * exist yet — so match a lazy list (vertical scroll *and* the ScrollToIndex
     * action; a plain verticalScroll container does not expose it) and step
     * through its items until the wanted node is really composed. A gesture
     * fling could skip the very card we are waiting for; scroll-to-index lands
     * on each item in turn. The stub destinations have no such list, so a wait
     * there simply polls instead of throwing.
     */
    private val verticalList = SemanticsMatcher("Stats lazy list") { node ->
        node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null &&
            node.config.getOrNull(SemanticsActions.ScrollToIndex) != null &&
            node.config.getOrNull(SemanticsProperties.CollectionInfo) != null
    }

    private fun waitForNode(matcher: SemanticsMatcher, timeoutMs: Long = 30_000) {
        var index = 0
        compose.waitUntil(timeoutMs) {
            // The bar's parent row is clickable, so its buttons live in the
            // unmerged tree; the card tags and list text do too.
            val found = compose.onAllNodes(matcher, useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
            if (!found) {
                compose.onAllNodes(verticalList).fetchSemanticsNodes().firstOrNull()?.let { list ->
                    // ScrollToIndex rejects an out-of-bounds index. The list
                    // publishes its own item count as a collection, so the walk
                    // advances one item per poll and stops at the last item —
                    // it cannot spin on item 0 or run past the list.
                    val info = list.config.getOrNull(SemanticsProperties.CollectionInfo)
                        ?: return@let
                    val last = (maxOf(info.rowCount, info.columnCount) - 1).coerceAtLeast(0)
                    compose.onNode(verticalList).performScrollToIndex(index.coerceAtMost(last))
                    index = minOf(index + 1, last)
                }
            }
            found
        }
    }

    private fun waitForText(text: String) =
        waitForNode(hasText(text, substring = true))

    private fun waitForBarAction(description: String) =
        waitForNode(hasContentDescription(description, substring = true))

    private fun waitForTag(tag: String) = waitForNode(hasTestTag(tag))

    private fun noSpinner() = compose.waitUntil(60_000) {
        compose.onAllNodes(hasProgressBarRangeInfo(androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate))
            .fetchSemanticsNodes().isEmpty()
    }

    /**
     * The scope a study push carried, decoded from the arguments Navigation
     * itself attached to the entry. [exactRoute] rebuilds the route string so
     * the test still checks the whole thing, including the absence of extra
     * scope flags.
     */
    private data class RecordedStudyRoute(
        val paperId: String?,
        val categories: String?,
        val leechesOnly: Boolean,
        val tag: String?,
        val mistakes: Boolean,
        val bookmarks: Boolean
    ) {
        fun exactRoute(): String = buildString {
            append("study/").append(paperId)
            val query = buildList {
                if (!categories.isNullOrEmpty()) add("categories=$categories")
                if (leechesOnly) add("leechesOnly=true")
                if (!tag.isNullOrEmpty()) add("tag=$tag")
                if (mistakes) add("mistakes=true")
                if (bookmarks) add("bookmarks=true")
            }
            if (query.isNotEmpty()) append("?").append(query.joinToString("&"))
        }
    }

    /**
     * navigation-runtime 2.10.2 makes every `navigate(String)` overload final
     * and routes it through a private NavControllerImpl, so a test
     * NavController cannot override `navigate` to record a route. A Navigator
     * *is* a public extension point: it receives every new NavBackStackEntry
     * and may decline to push it into its NavigatorState. This one records the
     * study push and pushes nothing, so no entry lifecycle exists for Activity
     * teardown to move from INITIALIZED straight to DESTROYED (the clash between
     * LifecycleRegistry 2.11.1 and navigation-compose 2.10.2).
     */
    @Navigator.Name(STATS_RECORDER_NAME)
    private class RecordingNavigator(
        private val onStudyNavigate: (RecordedStudyRoute) -> Unit
    ) : Navigator<NavDestination>() {

        override fun createDestination(): NavDestination = NavDestination(STATS_RECORDER_NAME)

        override fun navigate(
            entries: List<NavBackStackEntry>,
            navOptions: NavOptions?,
            navigatorExtras: Navigator.Extras?
        ) {
            entries.forEach { entry ->
                if (entry.destination.route?.startsWith("study/") == true) {
                    val args = entry.arguments
                    onStudyNavigate(
                        RecordedStudyRoute(
                            paperId = args?.getString("paperId"),
                            categories = args?.getString("categories"),
                            leechesOnly = args?.getBoolean("leechesOnly") == true,
                            tag = args?.getString("tag"),
                            mistakes = args?.getBoolean("mistakes") == true,
                            bookmarks = args?.getBoolean("bookmarks") == true
                        )
                    )
                }
            }
            // No state.push(entry): the recorded entry never joins a host
            // back stack, which is exactly what avoids the teardown crash.
        }
    }

    private val recordedStudyRoutes = mutableListOf<RecordedStudyRoute>()

    /**
     * Hosts StatsScreen directly on a bare NavController built with the
     * Application context (so there is no Activity lifecycle owner to attach
     * entry lifecycles to). The other two tests keep the NavHost/Back proof.
     */
    private fun hostWithRecordingNav() {
        recordedStudyRoutes.clear()
        val nav = NavController(app)
        val recorder = RecordingNavigator { recordedStudyRoutes += it }
        nav.navigatorProvider.addNavigator(recorder)
        // Mirror the study destination's real route, so the arguments decoded
        // by Navigation are the ones StatsScreen actually sent.
        val studyPattern =
            "study/{paperId}?categories={categories}&leechesOnly={leechesOnly}&tag={tag}&mistakes={mistakes}&bookmarks={bookmarks}"
        val graph = nav.createGraph(startDestination = "stats") {
            destination(NavDestinationBuilder<NavDestination>(recorder, "stats"))
            destination(NavDestinationBuilder<NavDestination>(recorder, studyPattern).apply {
                argument("paperId") { type = NavType.StringType }
                argument("categories") { type = NavType.StringType; defaultValue = "" }
                argument("leechesOnly") { type = NavType.BoolType; defaultValue = false }
                argument("tag") { type = NavType.StringType; defaultValue = "" }
                argument("mistakes") { type = NavType.BoolType; defaultValue = false }
                argument("bookmarks") { type = NavType.BoolType; defaultValue = false }
            })
        }
        nav.setGraph(graph, null)
        compose.setContent {
            MaterialTheme { StatsScreen(repository = repository, navController = nav) }
        }
        noSpinner()
    }

    private fun selectPaper() {
        compose.onAllNodesWithText(paperTitle, substring = false)[0]
            .performScrollTo().performClick()
        noSpinner()
    }

    private fun openRetentionTab() {
        compose.onAllNodesWithText(app.getString(R.string.tab_retention), substring = false)[0]
            .performScrollTo().performClick()
        noSpinner()
        // The spinner leaves before the follow-up reads land; wait for a chart
        // on this tab so a scope switch cannot be mistaken for a loaded slice.
        waitForTag("stats-retention-trend")
    }

    /**
     * A destination's composable is on screen before its navigation transition
     * finishes: the entry is held at STARTED until `markTransitionComplete`.
     * Popping an entry that is still INITIALIZED leaves it unable to accept the
     * ON_DESTROY that Activity teardown delivers, which LifecycleRegistry 2.11
     * rejects. The pushed entry, not `currentBackStackEntry`, is the one whose
     * state must be RESUMED; read it on the UI thread — it is a plain field.
     */
    private fun waitForStepEntryResumed(entry: NavBackStackEntry) {
        compose.waitUntil(30_000) {
            var resumed = false
            compose.runOnUiThread {
                resumed = entry.lifecycle.currentState == Lifecycle.State.RESUMED
            }
            resumed
        }
    }

    /** The popped entry must be gone before the test's Activity is destroyed. */
    private fun waitForEntryDestroyed(entry: NavBackStackEntry) {
        compose.waitUntil(30_000) {
            var destroyed = false
            compose.runOnUiThread {
                destroyed = entry.lifecycle.currentState == Lifecycle.State.DESTROYED
            }
            destroyed
        }
    }

    private fun goBackToStats() {
        // The category bar navigates from a coroutine after an IO lookup, so its
        // stub can first compose while the entry is still mid-transition. Wait
        // for that transition to finish before popping it.
        val step = checkNotNull(stepEntry) {
            "expected a pushed step entry after $stepNavigations"
        }
        val pushed = stepNavigations.size
        assertTrue(
            "a finding must push exactly one destination, got $pushed pushes: $stepNavigations",
            pushed == 1
        )
        waitForStepEntryResumed(step)
        compose.onNodeWithText("STUB_BACK").performClick()
        waitForEntryDestroyed(step)
        // A late push from the coroutine would leave a Study/Test destination
        // current even after the first entry was popped and destroyed.
        compose.waitUntil(30_000) { !isStep(currentRoute()) }
        assertTrue(
            "Back must leave no destination current, got ${currentRoute()} after $pushed push(es)",
            !isStep(currentRoute())
        )
        waitForText(app.getString(R.string.tab_retention))
        assertTrue(
            "Back must return to Statistics",
            compose.onAllNodesWithText("STUDY_DEST", substring = true)
                .fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodesWithText("TEST_DEST", substring = true)
                    .fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Back must not reopen the drill-down sheet",
            compose.onAllNodesWithTag("stats-card-study").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "no second destination push allowed, got ${stepNavigations.size}: $stepNavigations",
            stepNavigations.size == 1
        )
        compose.waitForIdle()
        assertTrue(
            "no second destination push after idle, got ${stepNavigations.size}: $stepNavigations",
            stepNavigations.size == 1
        )
    }

    @Test
    fun aRankedCardStudyActionOpensItsPaperAndBackReturns() {
        host()
        // WeakCardRow is clickable, which merges its stem and summary into one
        // semantics node; an exact text match never fires and the text arrives
        // after the spinner leaves.
        waitForText(questionText)
        compose.onAllNodesWithText(questionText, substring = true)[0]
            .performScrollTo().performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("stats-card-study").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("stats-card-study").performClick()

        waitForText("STUDY_DEST")
        assertTrue(
            "the card action must scope Study to the card's paper",
            compose.onAllNodesWithText(
                "STUDY_DEST paper=$paperId cats= tag=''", substring = true
            ).fetchSemanticsNodes().isNotEmpty()
        )
        goBackToStats()
    }

    @Test
    fun aTagBarRetestOpensATagScopedTestWithALengthAndBackReturns() {
        host()
        selectPaper()
        openRetentionTab()
        val retestTag = app.getString(R.string.stats_action_retest_these_a11y, tag)
        waitForBarAction(retestTag)
        compose.onNodeWithContentDescription(
            retestTag, substring = true, useUnmergedTree = true
        ).performScrollTo().performClick()

        waitForText("TEST_DEST")
        assertTrue(
            "the tag bar must scope the test to that tag with a startable length",
            compose.onAllNodesWithText(
                "TEST_DEST paper=$paperId cats= count=20 type='TAG' variant='$tag'",
                substring = true
            ).fetchSemanticsNodes().isNotEmpty()
        )
        goBackToStats()
    }

    @Test
    fun aCategoryBarStudyOpensThatCategory() {
        // Hosted without NavHost: a study NavBackStackEntry in the stub NavHost
        // intermittently reached Activity teardown at INITIALIZED and Lifecycle
        // 2.11.1 rejected the DESTROYED transition. [hostWithRecordingNav]
        // records the exact study route instead, with no entry lifecycle to
        // tear down. Back is proved by the two NavHost tests in this class.
        hostWithRecordingNav()
        selectPaper()
        openRetentionTab()
        val studyCategory = app.getString(R.string.stats_action_study_these_a11y, categoryTitle)
        waitForBarAction(studyCategory)
        compose.onNodeWithContentDescription(
            studyCategory, substring = true, useUnmergedTree = true
        ).performScrollTo().performClick()

        compose.waitUntil(20_000) { recordedStudyRoutes.isNotEmpty() }
        val recorded = checkNotNull(recordedStudyRoutes.singleOrNull()) {
            "a category bar must push exactly one Study destination, got $recordedStudyRoutes"
        }
        // Navigation decodes once; the route builder encodes the id once for
        // the comma-separated list, so a plain id arrives unchanged here.
        assertEquals(
            "the category bar must scope Study to that category id",
            "study/$paperId?categories=$categoryId",
            recorded.exactRoute()
        )
        assertFalse("a category bar must not set leechesOnly", recorded.leechesOnly)
        assertEquals("a category bar must not set a tag", "", recorded.tag)
        assertFalse("a category bar must not set mistakes", recorded.mistakes)
        assertFalse("a category bar must not set bookmarks", recorded.bookmarks)
        // No NavHost here, so a real Back pop cannot be shown; the sibling
        // tests own that proof. What this host still checks is that the tap
        // leaves Statistics composed and pushes no second destination.
        waitForText(app.getString(R.string.tab_retention))
        compose.waitForIdle()
        assertEquals("no second destination push allowed", 1, recordedStudyRoutes.size)
    }

    @Test
    fun allPapersRetentionBarsOfferNoCrossPaperAction() {
        host()
        openRetentionTab()
        // Each card is composed only after it is scrolled into view, so assert
        // while that card's bars are actually on screen — otherwise the absence
        // check passes vacuously. No paper chip was selected, so the tag,
        // category and interval slices must stay read-only.
        waitForTag("stats-interval-retention")
        assertTrue(
            "interval bars must not offer a cross-paper action",
            compose.onAllNodes(
                hasTestTag("stats-bar-study") and hasAnyAncestor(hasTestTag("stats-interval-retention")),
                useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty()
        )
        waitForTag("stats-tag-retention")
        assertTrue(
            "tag bar must not offer a cross-paper Study",
            compose.onAllNodesWithContentDescription(
                app.getString(R.string.stats_action_study_these_a11y, tag),
                substring = true, useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty()
        )
        waitForTag("stats-category-retention")
        assertTrue(
            "category bar must not offer a cross-paper Retest",
            compose.onAllNodesWithContentDescription(
                app.getString(R.string.stats_action_retest_these_a11y, categoryTitle),
                substring = true, useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty()
        )
    }
}
