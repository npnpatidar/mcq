package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.DailyGoal
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.TestSnapshot
import com.mcqapp.domain.TestType
import com.mcqapp.domain.UnfinishedTest
import com.mcqapp.ui.common.DailyGoalIndicator
import com.mcqapp.ui.common.UnfinishedTestCard
import com.mcqapp.ui.study.OptionMark
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

private const val TARGET_MENU = "library-home-menu"
private const val TARGET_STUDY = "library-home-study"
private const val TARGET_BROWSE = "library-home-browse"
private const val TARGET_ADD = "library-home-add"
private const val TARGET_IMPORT = "library-home-import"

/**
 * The sample paper card's real counts: the one canonical demo-paper spec
 * every Library demo that draws the "General Science" paper agrees on —
 * 120 questions, 30 minutes, -0.25 negative marking, with the school-course
 * description its card shows (demo_library_home_paper_description).
 */
private const val SAMPLE_QUESTIONS = 120
private const val SAMPLE_MINUTES = 30
private const val SAMPLE_NEGATIVE = 0.25

/** The sample daily-goal gauge and saved test the real library header shows. */
private val SAMPLE_GOAL_PROGRESS = DailyGoal.progress(reviews = 12, count = 20, enabled = true)
private val SAMPLE_UNFINISHED_TEST = UnfinishedTest(
    snapshot = TestSnapshot(
        paperId = "demo-library-home",
        categoryIds = emptyList(),
        testType = TestType.BALANCED.name,
        requestedCount = 20
    ),
    answeredCount = 7
)

/**
 * Which screen the scene shows. The real entry points leave the library: Study
 * opens the study screen, Browse the browse screen, and the add FAB the New
 * paper dialog. The drawer's Import launches the system file picker, which
 * no scene draws, so it has no phase: the tap hides the finger for that beat
 * and the loop resets. Each phase after a tap is that control's real effect,
 * drawn with the real screen's own copy, controls and icons.
 */
private enum class LibraryHomePhase { HOME, STUDY, BROWSE, NEW_PAPER }

/**
 * The Library home, played as a scene a script loops through.
 *
 * This is a faithful, full-screen redraw of the real library screen: the top
 * app bar (menu, title, overflow), the daily-goal gauge and the saved-test card
 * the real list opens with, a paper card with its real counts and actions, the
 * add-paper FAB, and a drawer that lists the real destinations in the real
 * order. The script walks the key entry points and plays each one's real
 * effect: a tap on Study opens the study screen on the paper, a tap on Browse
 * opens the browse screen, a tap on the + FAB opens the New paper dialog, and
 * a tap on Import in the menu drawer launches the system file picker, which
 * this scene does not show (the import preview itself is ImportPreviewDemo's
 * scene, with its own picked file's values).
 *
 * The final frame leaves the Study action highlighted, so a parked stage still
 * shows where to tap to start studying.
 *
 * Everything is drawn with the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun LibraryHomeDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The library home list scrolls on the real screen (its LazyColumn);
    // the drawer and the study/browse bodies own their scroll regions.
    val homeScroll = remember { DemoScroll() }
    // Which screen the scene currently shows; HOME is the library itself, and
    // NEW_PAPER is the library with the New paper dialog over it.
    var phase by remember { mutableStateOf(LibraryHomePhase.HOME) }
    var studyHighlighted by remember { mutableStateOf(false) }
    var browseHighlighted by remember { mutableStateOf(false) }
    var fabHighlighted by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var importHighlighted by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the Study action is highlighted, so a
            // parked stage points at the action that opens study.
            phase = LibraryHomePhase.HOME
            menuOpen = false
            importHighlighted = false
            fabHighlighted = false
            browseHighlighted = false
            studyHighlighted = true
            homeScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // Reset so every loop starts on the plain library home, scrolled
            // to its top.
            phase = LibraryHomePhase.HOME
            studyHighlighted = false
            browseHighlighted = false
            fabHighlighted = false
            menuOpen = false
            importHighlighted = false
            finger.hide()
            homeScroll.state.scrollTo(0)
            delay(800)

            // 1. Tap Study on the first paper: the real action opens the
            // study screen on that paper. The card sits below the home
            // list's fold, so scroll it into view before tapping.
            finger.hide()
            homeScroll.scrollToTarget(targets, TARGET_STUDY)
            finger.show(targets.center(TARGET_STUDY) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_STUDY))
            finger.tap()
            phase = LibraryHomePhase.STUDY
            delay(350)
            finger.hide()
            delay(1650)

            // 2. Back on the library home, tap Browse on the same paper: the
            // real action opens the browse screen on that paper.
            phase = LibraryHomePhase.HOME
            delay(200)
            finger.hide()
            homeScroll.scrollToTarget(targets, TARGET_BROWSE)
            finger.show(targets.center(TARGET_BROWSE) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_BROWSE))
            finger.tap()
            phase = LibraryHomePhase.BROWSE
            delay(350)
            finger.hide()
            delay(1450)

            // 3. Back on the library home, tap the + FAB: the real action
            // opens the New paper dialog.
            phase = LibraryHomePhase.HOME
            delay(200)
            finger.show(targets.center(TARGET_ADD) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_ADD))
            finger.tap()
            phase = LibraryHomePhase.NEW_PAPER
            fabHighlighted = true
            delay(1400)

            // 4. With the dialog closed, open the menu from the top bar.
            phase = LibraryHomePhase.HOME
            fabHighlighted = false
            delay(200)
            finger.show(targets.center(TARGET_MENU) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            menuOpen = true
            delay(900)

            // 5. Tap Import in the menu drawer: the real action launches
            // the system file picker (LibraryScreen.kt:352). That picker is
            // not shown and no preview form is invented from the library
            // paper's counts — every value on the real import screen comes
            // from the picked file — so the finger hides for the picker
            // beat and the loop resets to the library home.
            finger.moveTo(targets.center(TARGET_IMPORT))
            finger.tap()
            importHighlighted = true
            delay(350)
            menuOpen = false
            finger.hide()
            delay(1650)

            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        when (phase) {
            LibraryHomePhase.HOME, LibraryHomePhase.NEW_PAPER -> {
                // The library home, with the New paper dialog over it in the
                // NEW_PAPER phase.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    LibraryTopBar(
                        menuHighlighted = menuOpen,
                        targets = targets
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    // The real list's item order: the daily-goal gauge, a saved test,
                    // then the papers. It scrolls in a height-bounded viewport
                    // (the real LazyColumn), with the real 16dp content
                    // padding and the 88dp bottom padding that keeps the
                    // add-paper FAB from covering a row.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .viewport(homeScroll)
                            .padding(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 88.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DailyGoalIndicator(SAMPLE_GOAL_PROGRESS)
                        UnfinishedTestCard(saved = SAMPLE_UNFINISHED_TEST, onResume = {})
                        PaperCardScene(
                            paperNameRes = R.string.demo_library_home_paper_name,
                            questions = SAMPLE_QUESTIONS,
                            minutes = SAMPLE_MINUTES,
                            due = 3,
                            fresh = 2,
                            studyHighlighted = studyHighlighted,
                            browseHighlighted = browseHighlighted,
                            showTargets = true,
                            targets = targets
                        )
                    }
                }

                // The add-paper FAB, like the real library screen.
                val fabBorder = if (fabHighlighted) {
                    Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                } else {
                    Modifier
                }
                FloatingActionButton(
                    onClick = {},
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .then(fabBorder)
                        .demoTarget(targets, TARGET_ADD),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.new_paper)
                    )
                }

                if (menuOpen) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    )
                    LibraryDrawerOverlay(
                        importHighlighted = importHighlighted,
                        targets = targets,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )
                }

                if (phase == LibraryHomePhase.NEW_PAPER) {
                    // The New paper dialog, over a scrim, like a real modal.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    )
                    NewPaperDialogFrame(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .fillMaxHeight(0.94f)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Study opens on the paper: the real study screen's frame.
            LibraryHomePhase.STUDY -> StudyScreenFrame()

            // Browse opens on the paper: the real browse screen's frame.
            LibraryHomePhase.BROWSE -> BrowseScreenFrame()
        }

        finger.Draw()
    }
}

/**
 * The real navigation drawer: "Menu", the action rows in their shipped order
 * (History, Sessions, Statistics, Bookmarks, Tags, Search, Passages, Settings,
 * AI schemas), then the papers, then Import. One paper row stands for the
 * paper list; the card copy names that the real drawer lists every paper.
 */
@Composable
private fun LibraryDrawerOverlay(
    importHighlighted: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    // Material3's modal drawer width (360dp at most), never a fixed demo width.
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .widthIn(max = 360.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 12.dp)
        ) {
            Text(
                text = stringResource(R.string.menu),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
            )
            HorizontalDivider()
            // The real drawer's destinations and papers scroll in its list
            // (LibraryDrawer.kt:103); Import stays pinned below it.
            val drawerScroll = remember { DemoScroll() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .viewport(drawerScroll)
            ) {
            // The action rows, in the order the real drawer lists them, with
            // the real drawer's own icons.
            DrawerRow(R.string.history, Icons.Default.History)
            DrawerRow(R.string.sessions, Icons.Default.DateRange)
            DrawerRow(R.string.stats, Icons.Default.QueryStats)
            DrawerRow(R.string.bookmarks, Icons.Default.Bookmark)
            DrawerRow(R.string.tags_screen_title, Icons.Default.Sell)
            DrawerRow(R.string.search, Icons.Default.Search)
            DrawerRow(R.string.passages, Icons.AutoMirrored.Filled.Notes)
            DrawerRow(R.string.settings, Icons.Default.Settings)
            DrawerRow(R.string.ai_schemas, Icons.AutoMirrored.Filled.Notes)
            HorizontalDivider()
            // One paper row stands for the paper list, drawn as the real
            // drawer's paper row: chevron leading, the title weighted in
            // titleSmall (LibraryDrawer.kt:273-297) — not a destination row.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.demo_library_home_paper_name),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            }
            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val importBorder = if (importHighlighted) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.onPrimaryContainer)
                } else {
                    null
                }
                Button(
                    onClick = {},
                    border = importBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .demoTarget(targets, TARGET_IMPORT),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.FileUpload, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.import_questions))
                }
            }
        }
    }
}

@Composable
private fun DrawerRow(@StringRes labelRes: Int, icon: ImageVector) {
    Row(
        // The real drawer's rows are 48dp tall and its list scrolls. Drawn
        // tighter here, so every destination fits the stage at once and the
        // Import action below them stays on screen with no scroll.
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun LibraryTopBar(
    menuHighlighted: Boolean,
    targets: DemoTargets
) {
    val menuTint = if (menuHighlighted) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.demoTarget(targets, TARGET_MENU).size(48.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.List,
                contentDescription = stringResource(R.string.open_menu),
                tint = menuTint
            )
        }
        Text(
            text = stringResource(R.string.mcq_app),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.library_more_actions)
            )
        }
    }
}

/** One paper card, modelled on the real library card. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaperCardScene(
    @StringRes paperNameRes: Int,
    questions: Int,
    minutes: Int,
    due: Int,
    fresh: Int,
    studyHighlighted: Boolean,
    browseHighlighted: Boolean,
    showTargets: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(paperNameRes),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // The real card's description line (at most two lines),
                    // shown because this paper has one.
                    Text(
                        text = stringResource(R.string.demo_library_home_paper_description),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    // The real card's summary line: the question plural, with
                    // the minute and negative terms only when non-zero.
                    Text(
                        buildString {
                            append(
                                pluralStringResource(
                                    R.plurals.r2_lib_questions_count,
                                    questions,
                                    questions
                                )
                            )
                            if (minutes > 0) {
                                append(" • ")
                                append(stringResource(R.string.r2_lib_minutes, minutes))
                            }
                            if (SAMPLE_NEGATIVE > 0.0) {
                                append(" • ")
                                append(stringResource(R.string.r2_lib_negative, SAMPLE_NEGATIVE))
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Visibility,
                        contentDescription = stringResource(R.string.show_categories)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Tune,
                        contentDescription = stringResource(R.string.manage)
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            val studyBorder = if (studyHighlighted) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.onTertiaryContainer)
            } else {
                null
            }
            val studyModifier = if (showTargets) {
                Modifier.fillMaxWidth().demoTarget(targets, TARGET_STUDY)
            } else {
                Modifier.fillMaxWidth()
            }
            Button(
                onClick = {},
                border = studyBorder,
                modifier = studyModifier,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary
                )
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(4.dp))
                Text(
                    when {
                        due > 0 && fresh > 0 -> stringResource(R.string.paper_study_due_new, due, fresh)
                        due > 0 -> stringResource(R.string.paper_study_due, due)
                        fresh > 0 -> stringResource(R.string.paper_study_new, fresh)
                        else -> stringResource(R.string.study)
                    }
                )
            }

            Spacer(Modifier.height(8.dp))
            // Mirrors the real paper card's action row exactly as shipped:
            // Test and Browse are labelled buttons, everything else is
            // icon-only, and Add question sits icon-only after Browse. The
            // leech and Mistakes icons only appear on a real card when their
            // counts are non-zero; this demo paper has neither, so — like a
            // real card with zero leeches and mistakes — they are omitted.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(onClick = {}) {
                    Icon(Icons.Default.FactCheck, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.of_test))
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.FileDownload,
                        contentDescription = stringResource(R.string.export)
                    )
                }
                val browseBorder = if (browseHighlighted) {
                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                } else {
                    null
                }
                val browseModifier = if (showTargets) {
                    Modifier.demoTarget(targets, TARGET_BROWSE)
                } else {
                    Modifier
                }
                Button(
                    onClick = {},
                    border = browseBorder,
                    modifier = browseModifier
                ) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.of_browse))
                }
                // Add question: icon-only, positioned after Browse (the real
                // card's compact Add IconButton), labelled only by its
                // content description — no visible text, no Button.
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_question)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.CreateNewFolder,
                        contentDescription = stringResource(R.string.add_category)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = stringResource(R.string.edit_paper)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.of_more_actions)
                    )
                }
            }
        }
    }
}

/**
 * The real study screen, opened by the card's Study action: the sticky header
 * (back, the paper title with no scope line — a whole-paper sitting shows none
 * — the card overflow, the bookmark toggle and Done), the question card with
 * its option rows, and the pre-reveal footer with the guess toggle and Check
 * (StudyScreen.kt:1018-1256, 1387-1536, 830-935).
 */
@Composable
private fun StudyScreenFrame(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = stringResource(R.string.demo_library_home_paper_name),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.suspend_card_actions)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.BookmarkBorder,
                        contentDescription = stringResource(R.string.bookmark_question),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.done_for_now))
                }
            }
            // The header's second, always-present row: the session tally and
            // minutes beside the dwell clock (StudyScreen.kt:1244-1380). A
            // just-opened sitting has reviewed nothing and banked no dwell.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reviewed_this_session, 0),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.heightIn(min = 20.dp)
                    )
                    Text(
                        text = pluralStringResource(R.plurals.session_elapsed_minutes, 0, 0),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = Dwell.format(0),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = stringResource(
                            R.string.r2_study_clock_state,
                            stringResource(R.string.r2_study_pause),
                            stringResource(R.string.r2_study_band_neutral)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // The question card, as Study opens it: the stem and the option
            // rows, all unanswered. The body scrolls on the real screen
            // (StudyBody's weight(1f) scroll column above its fixed footer),
            // so the card sits in a height-bounded scroll viewport. This
            // sitting's first card is a due card, whose reason shows no
            // label (StudyScreen.kt:1431-1461: DUE draws nothing).
            val studyScroll = remember { DemoScroll() }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(studyScroll)
                    .padding(12.dp)
            ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = stringResource(R.string.demo_library_home_study_question),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(12.dp))
                    StudyOptionRow(textRes = R.string.demo_library_home_study_option_a)
                    Spacer(Modifier.height(8.dp))
                    StudyOptionRow(textRes = R.string.demo_library_home_study_option_b)
                    Spacer(Modifier.height(8.dp))
                    StudyOptionRow(textRes = R.string.demo_library_home_study_option_c)
                }
            }
            }

            // The pre-reveal footer: the guess toggle and the Check action.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Casino,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.guessing))
                        Text(
                            stringResource(R.string.guessing_this_is_a_guess),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(checked = false, onCheckedChange = {})
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {},
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.check))
                }
            }
        }
    }
}

/**
 * One study option row, drawn like Study's: the shared mark in its slot and
 * bodyLarge text over a 48 dp minimum height (StudyScreen.kt:1505-1536,
 * 1618-1625).
 */
@Composable
private fun StudyOptionRow(textRes: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .height(48.dp)
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OptionMark(mark = "○", color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * The real browse screen, opened by the card's Browse action: the top bar
 * (back, the paper title, then the icon-only Add question, Duplicates and
 * Select actions), the sticky search field with its filter toggle, and the
 * question rows with their real tick and circle marks
 * (BrowseScreen.kt:407-470, 867-1000, 2288-2450).
 */
@Composable
private fun BrowseScreenFrame(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back)
                    )
                }
                Text(
                    text = stringResource(R.string.demo_library_home_paper_name),
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = stringResource(R.string.add_question)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.CopyAll,
                        contentDescription = stringResource(R.string.duplicates_title)
                    )
                }
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Checklist,
                        contentDescription = stringResource(R.string.select)
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                // The sticky controls: the search field with its filter
                // toggle drawn beside it as a plain icon (BrowseScreen.kt:
                // 920-975) — the script never taps it, so it carries no
                // click. The trailing slot is the clear-text X, shown
                // only for a non-empty query, and this field is empty. The
                // question list below scrolls under the sticky controls.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = "",
                        onValueChange = {},
                        readOnly = true,
                        label = {
                            Text(
                                stringResource(R.string.search_text_tags_options),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.r2_browse_show_filters),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                val browseScroll = remember { DemoScroll() }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .viewport(browseScroll)
                ) {

                // The question row, as the real list draws it: the category
                // label, the index, the stem and every option with its mark.
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.demo_library_home_browse_category),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = stringResource(R.string.editor_index, 1),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            Text(
                                text = stringResource(R.string.demo_library_home_browse_question),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        BrowseOptionRow(
                            textRes = R.string.demo_library_home_browse_option_a,
                            correct = true
                        )
                        BrowseOptionRow(
                            textRes = R.string.demo_library_home_browse_option_b,
                            correct = false
                        )
                        BrowseOptionRow(
                            textRes = R.string.demo_library_home_browse_option_c,
                            correct = false
                        )
                        // The row's bottom action row, as every real Browse
                        // row carries it (BrowseScreen.kt:2452 onward):
                        // move up/down, edit, move to position, bookmark,
                        // delete.
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BrowseRowAction(Icons.Default.KeyboardArrowUp, R.string.move_up)
                            BrowseRowAction(Icons.Default.KeyboardArrowDown, R.string.move_down)
                            BrowseRowAction(Icons.Default.Edit, R.string.edit_question)
                            BrowseRowAction(
                                Icons.Default.KeyboardArrowDown,
                                R.string.browse_move_to_position
                            )
                            BrowseRowAction(Icons.Default.BookmarkBorder, R.string.browse_add_bookmark)
                            BrowseRowAction(Icons.Default.Delete, R.string.delete_question)
                        }
                    }
                }
                }
            }
        }
    }
}

/** One icon-only action of a Browse row's bottom action row (48dp box). */
@Composable
private fun BrowseRowAction(icon: ImageVector, labelRes: Int) {
    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = stringResource(labelRes))
    }
}

/**
 * One browse option row, with the real tick and circle marks the browse card
 * draws (BrowseScreen.kt:2430-2450).
 */
@Composable
private fun BrowseOptionRow(textRes: Int, correct: Boolean) {
    Row(modifier = Modifier.padding(vertical = 2.dp)) {
        Text(
            text = if (correct) "✓" else "○",
            color = if (correct) {
                verdictColors().correctBorder
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.width(20.dp)
        )
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

/**
 * The real New paper dialog, opened by the add-paper FAB: the create title,
 * the four fields the real dialog shows on a create, and its Save and Cancel
 * actions (LibraryScreen.kt PaperDialog, LibraryDialogs.kt).
 */
@Composable
private fun NewPaperDialogFrame(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        // Height-bounded by the stage: the fields scroll in the bounded
        // slot while Save/Cancel stay pinned below.
        val dialogScroll = remember { DemoScroll() }
        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
            Text(
                text = stringResource(R.string.new_paper),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(16.dp))
            Column(modifier = Modifier.weight(1f).viewport(dialogScroll)) {
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.title)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            // No line limits, as the real field: it grows from one line.
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.description)) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.duration_minutes_0_untimed)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = "",
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.negative_marking_e_g_0_33)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            }
            Spacer(Modifier.height(16.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.save))
                }
            }
        }
    }
}

