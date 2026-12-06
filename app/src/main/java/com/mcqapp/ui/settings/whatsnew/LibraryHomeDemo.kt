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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.mcqapp.domain.TestSnapshot
import com.mcqapp.domain.TestType
import com.mcqapp.domain.UnfinishedTest
import com.mcqapp.ui.common.DailyGoalIndicator
import com.mcqapp.ui.common.UnfinishedTestCard
import kotlinx.coroutines.delay

private const val TARGET_MENU = "library-home-menu"
private const val TARGET_STUDY = "library-home-study"
private const val TARGET_BROWSE = "library-home-browse"
private const val TARGET_ADD = "library-home-add"
private const val TARGET_IMPORT = "library-home-import"

/** The sample paper card's real counts: 24 questions, 30 minutes. */
private const val SAMPLE_QUESTIONS = 24
private const val SAMPLE_MINUTES = 30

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
 * The Library home, played as a scene a script loops through.
 *
 * This is a faithful, full-screen redraw of the real library screen: the top
 * app bar (menu, title, overflow), the daily-goal gauge and the saved-test card
 * the real list opens with, a paper card with its real counts and actions, the
 * add-paper FAB, and a drawer that lists the real destinations in the real
 * order. The script walks the key entry points: open a paper to study, browse
 * it, add a new paper, then open the menu and import.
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
            menuOpen = false
            importHighlighted = false
            fabHighlighted = false
            browseHighlighted = false
            studyHighlighted = true
            finger.hide()
        },
        script = {
            // Reset so every loop starts on the plain library home.
            studyHighlighted = false
            browseHighlighted = false
            fabHighlighted = false
            menuOpen = false
            importHighlighted = false
            finger.hide()
            delay(800)

            // 1. Tap Study on the first paper to open it for study.
            finger.show(targets.center(TARGET_STUDY) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_STUDY))
            finger.tap()
            studyHighlighted = true
            delay(1400)

            // 2. Tap Browse on the same paper to open it for browsing.
            studyHighlighted = false
            finger.moveTo(targets.center(TARGET_BROWSE))
            finger.tap()
            browseHighlighted = true
            delay(1200)

            // 3. Tap the + FAB to add a new paper.
            browseHighlighted = false
            finger.moveTo(targets.center(TARGET_ADD))
            finger.tap()
            fabHighlighted = true
            delay(1200)

            // 4. Open the menu from the top bar.
            fabHighlighted = false
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            menuOpen = true
            delay(900)

            // 5. Tap Import in the menu drawer.
            finger.moveTo(targets.center(TARGET_IMPORT))
            finger.tap()
            importHighlighted = true
            delay(1600)

            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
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
            // then the papers. The bottom padding is the real list's scroll
            // padding, so the add-paper FAB never covers a row.
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = 8.dp,
                        bottom = 88.dp
                    ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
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
    Surface(
        modifier = modifier
            .fillMaxHeight()
            .width(280.dp),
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
            // One paper row stands for the paper list; a chevron opens its
            // categories, exactly as the real drawer's paper row does.
            DrawerRow(R.string.demo_library_home_paper_name, Icons.AutoMirrored.Filled.KeyboardArrowRight)
            Spacer(Modifier.weight(1f))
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
                    Spacer(Modifier.height(2.dp))
                    // The real card's summary line: the question plural and
                    // the minute term joined with the real " • ".
                    Text(
                        buildString {
                            append(
                                pluralStringResource(
                                    R.plurals.r2_lib_questions_count,
                                    questions,
                                    questions
                                )
                            )
                            append(" • ")
                            append(stringResource(R.string.r2_lib_minutes, minutes))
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