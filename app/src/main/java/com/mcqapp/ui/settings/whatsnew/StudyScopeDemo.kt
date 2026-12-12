package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.Dwell
import com.mcqapp.domain.Study
import com.mcqapp.ui.study.OptionMark
import com.mcqapp.ui.study.ScopeChoice
import com.mcqapp.ui.study.canStartScope
import com.mcqapp.ui.study.studyDwellBandRes
import com.mcqapp.ui.theme.clockBandColors
import kotlinx.coroutines.delay

/** The Study header overflow: the scope picker lives in it. */
private const val TARGET_MENU = "study-scope-menu"

/** The menu row that opens the scope picker. */
private const val TARGET_MENU_SCOPE = "study-scope-menu-item"

/** The "By tag" choice in the scope picker. */
private const val TARGET_BY_TAG = "study-scope-by-tag"

/** The Start studying action in the scope picker. */
private const val TARGET_START = "study-scope-start"

private enum class DemoScopeChoice { WHOLE, TAG, MISTAKES, BOOKMARKS }

/**
 * The study-scope feature, played as a scene a script loops through. The scene
 * follows what a learner really does in Study: it starts on the main Study
 * screen, opens the overflow menu, chooses "Study scope", then narrows the
 * sitting to a tag and taps "Start studying".
 *
 * This pass shows the by-tag path with a real sample tag. The opening frame is
 * the full Study screen (top bar, stats, question card and answer options) so
 * the menu entry point is in context. Tapping Start studying ends that sitting
 * and opens a fresh one scoped to the tag, exactly as the real picker does
 * (`onPickTag` stops the sitting and pushes a new study route), so the end
 * frame is the Study screen with a fresh tally: nothing reviewed, no time on
 * the clock, and a 0:00 reading whose band the real rule gives the neutral
 * tint, under the scope label the real header prints for that sitting.
 *
 * The fresh screen carries the "By tag: <name>" scope label the real header
 * draws for a scoped sitting. The label is the Study header's own
 * `of_scope_tag` copy, which StudyViewModel resolves from the scope the sitting
 * was opened with (StudyViewModel.kt) and StudyScreen prints
 * (StudyScreen.kt:1125-1137), so the scene draws it with the same name and the
 * sample tag the picker picked.
 *
 * Two regions scroll, each a [DemoScroll] viewport bounded exactly as the
 * real screen bounds it: the question-card body, and the picker's choice
 * list. The picker dialog itself is bounded to a fraction of the stage, so
 * its height never changes when the by-tag branch appears mid-script, and
 * its Cancel/Start actions stay fixed below the scrolling list, as a real
 * AlertDialog keeps its buttons fixed.
 *
 * Everything is drawn from the app's own composables and theme tokens, so the
 * scene reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun StudyScopeDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val bodyScroll = remember { DemoScroll() }
    val dialogScroll = remember { DemoScroll() }
    var menuOpen by remember { mutableStateOf(false) }
    var dialogOpen by remember { mutableStateOf(false) }
    var choice by remember { mutableStateOf(DemoScopeChoice.WHOLE) }
    var selectedTag by remember { mutableStateOf(false) }
    // True once Start studying is tapped: the picker has closed and a fresh
    // sitting has begun, the card content standing in for the tag's first card.
    var tagScopeStarted by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            menuOpen = false
            dialogOpen = false
            tagScopeStarted = true
            bodyScroll.state.scrollTo(0)
            dialogScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // 0. Rest on the main Study screen so the starting point is clear.
            menuOpen = false
            dialogOpen = false
            choice = DemoScopeChoice.WHOLE
            selectedTag = false
            tagScopeStarted = false
            bodyScroll.state.scrollTo(0)
            dialogScroll.state.scrollTo(0)
            finger.hide()
            delay(1200)
            // 1. Move to the overflow menu in the Study top bar and open it.
            finger.show(targets.center(TARGET_MENU) + Offset(0f, 180f))
            delay(300)
            finger.moveTo(targets.center(TARGET_MENU))
            delay(150)
            finger.tap()
            menuOpen = true
            delay(1100)
            // 2. Open the Study scope picker from the menu.
            finger.moveTo(targets.center(TARGET_MENU_SCOPE))
            delay(150)
            finger.tap()
            menuOpen = false
            dialogOpen = true
            delay(1100)
            // 3. Narrow the sitting to a tag. The chip can sit below the
            // dialog list's fold, so scroll it into view before tapping.
            dialogScroll.scrollToTarget(targets, TARGET_BY_TAG)
            finger.moveTo(targets.center(TARGET_BY_TAG))
            delay(150)
            finger.tap()
            choice = DemoScopeChoice.TAG
            delay(900)
            // 4. Pick the sample tag, then start studying. Scroll the tag
            // row into view first, then re-read its centre.
            dialogScroll.scrollToTarget(targets, "study-scope-tag")
            val tagCenter = targets.center("study-scope-tag")
            if (tagCenter != Offset.Zero) {
                finger.moveTo(tagCenter)
                delay(150)
                finger.tap()
                selectedTag = true
                delay(900)
            } else {
                selectedTag = true
                delay(500)
            }
            finger.moveTo(targets.center(TARGET_START))
            delay(150)
            finger.tap()
            // The real picker's confirm stops this sitting and pushes a new
            // study route for the tag (StudyScreen.kt, onPickTag). The scene
            // answers the tap with the same visible effect: the picker closes
            // and the Study screen behind it shows a fresh sitting.
            dialogOpen = false
            tagScopeStarted = true
            delay(1800)
            finger.hide()
            delay(900)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        // The main Study screen: top bar, stats, and the question card.
        Column(modifier = Modifier.fillMaxSize()) {
            StudyTopBar(targets = targets, freshSitting = tagScopeStarted)
            StudyQuestionCard(scroll = bodyScroll, modifier = Modifier.weight(1f))
            StudyFooter()
        }

        if (menuOpen) {
            StudyOverflowMenu(
                targets = targets,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 48.dp, end = 4.dp)
            )
        }

        if (dialogOpen) {
            // A real AlertDialog dims the window behind it; the scrim here
            // does the same inside the stage (StudyScopeDialog.kt:90).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.extraLarge,
                    tonalElevation = 6.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                        .fillMaxHeight(0.92f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(16.dp)
                    ) {
                        Text(
                            stringResource(R.string.of_study_scope),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(12.dp))
                        // The choice list is the picker's scrolling region
                        // (StudyScopeDialog.kt:96 in the real AlertDialog).
                        // The dialog surface is bounded to a fraction of the
                        // stage, so this region's height never changes when
                        // the by-tag branch appears mid-script.
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .viewport(dialogScroll)
                        ) {
                            FilterChip(
                                selected = choice == DemoScopeChoice.WHOLE,
                                onClick = {},
                                label = {
                                    Text(
                                        stringResource(R.string.of_scope_whole),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                            Spacer(Modifier.height(6.dp))
                            FilterChip(
                                selected = choice == DemoScopeChoice.MISTAKES,
                                onClick = {},
                                label = {
                                    Text(
                                        stringResource(R.string.of_scope_mistakes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                            Spacer(Modifier.height(6.dp))
                            FilterChip(
                                selected = choice == DemoScopeChoice.TAG,
                                onClick = {},
                                label = {
                                    Text(
                                        stringResource(R.string.of_scope_tag_choice),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.demoTarget(targets, TARGET_BY_TAG)
                            )
                            if (choice == DemoScopeChoice.TAG) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    stringResource(R.string.of_scope_pick_tag),
                                    style = MaterialTheme.typography.labelLarge
                                )
                                Spacer(Modifier.height(4.dp))
                                // Only the by-tag branch of the real picker is drawn:
                                // the mistakes-save button and the empty-tag message
                                // are not part of this scene (StudyScopeDialog.kt:130-152).
                                FilterChip(
                                    selected = selectedTag,
                                    onClick = {},
                                    label = {
                                        Text(
                                            stringResource(
                                                R.string.name_count_line,
                                                stringResource(R.string.demo_study_scope_tag_name),
                                                1
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.demoTarget(targets, "study-scope-tag")
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            FilterChip(
                                selected = choice == DemoScopeChoice.BOOKMARKS,
                                onClick = {},
                                label = {
                                    Text(
                                        stringResource(
                                            R.string.name_count_line,
                                            stringResource(R.string.of_scope_bookmarks),
                                            2
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = {}) {
                                Text(stringResource(R.string.cancel))
                            }
                            TextButton(
                                onClick = {},
                                // The real picker keeps Start disabled until the
                                // choice is actionable: a By-tag sitting needs a
                                // tag (StudyScopeDialog.kt:183-196).
                                enabled = canStartScope(
                                    when (choice) {
                                        DemoScopeChoice.TAG -> ScopeChoice.TAG
                                        DemoScopeChoice.MISTAKES -> ScopeChoice.MISTAKES
                                        DemoScopeChoice.BOOKMARKS -> ScopeChoice.BOOKMARKS
                                        DemoScopeChoice.WHOLE -> ScopeChoice.WHOLE
                                    },
                                    if (selectedTag) {
                                        stringResource(R.string.demo_study_scope_tag_name)
                                    } else {
                                        ""
                                    }
                                ),
                                modifier = Modifier.demoTarget(targets, TARGET_START)
                            ) {
                                Text(stringResource(R.string.of_scope_start))
                            }
                        }
                    }
                }
            }
        }
        finger.Draw()
    }
}

/**
 * A genuine-looking Study top bar: back, paper title, overflow, bookmark, done.
 *
 * A by-tag sitting prints the scope label under the title, exactly as the real
 * Study header does: the label is the Study screen's own `of_scope_tag` copy
 * (StudyViewModel.kt resolves it from the scope, StudyScreen.kt prints it), and
 * it appears with the tag the picker picked. A whole-paper sitting prints no
 * second line at all, exactly as the real header does not.
 */
@Composable
private fun StudyTopBar(
    targets: DemoTargets,
    freshSitting: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Text(
                        stringResource(R.string.demo_study_scope_paper_name),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // The scope label for the by-tag sitting the Start tap opened:
                    // the Study header's own copy, with the sample tag the picker
                    // picked, and it stays absent before the tap because a
                    // whole-paper sitting prints no label.
                    if (freshSitting) {
                        Text(
                            stringResource(
                                R.string.of_scope_tag,
                                stringResource(R.string.demo_study_scope_tag_name)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .demoTarget(targets, TARGET_MENU),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.suspend_card_actions),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.BookmarkBorder,
                        contentDescription = stringResource(R.string.bookmark_question),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = {}) {
                    Text(
                        stringResource(R.string.done_for_now),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            StudyStatsRow(freshSitting = freshSitting)
        }
    }
}

/**
 * The two-line stats row: reviewed + session time on the left, the clock on the
 * right with its verb · band second line, exactly as Study always renders it
 * (StudyScreen.kt:1310-1335). The clock reading is formatted by the real clock
 * formatter and the band comes from the real rule on that reading.
 */
@Composable
private fun StudyStatsRow(freshSitting: Boolean, modifier: Modifier = Modifier) {
    val clockColors = clockBandColors()
    // A fresh sitting has nothing behind it: 0 reviewed, 0 minutes and a 0 s
    // clock whose band the real rule gives the neutral tint. Before Start the
    // sitting has three cards and two minutes behind it, with the clock at
    // 18 s.
    val clockSeconds = if (freshSitting) 0L else 18L
    val reviewed = if (freshSitting) 0 else 3
    val sessionMinutes = if (freshSitting) 0 else 2
    val dwellBand = Study.dwellBand(clockSeconds, Study.FAST_SECONDS, Study.SLOW_SECONDS)
    val clockColor = when (dwellBand) {
        Study.DwellBand.NEUTRAL -> MaterialTheme.colorScheme.onSurface
        Study.DwellBand.EASY -> clockColors.easy
        Study.DwellBand.GOOD -> clockColors.good
        Study.DwellBand.HARD -> clockColors.hard
    }
    val bandLabel = stringResource(studyDwellBandRes(dwellBand))
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.reviewed_this_session, reviewed),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                pluralStringResource(R.plurals.session_elapsed_minutes, sessionMinutes, sessionMinutes),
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
                    tint = clockColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = Dwell.format(clockSeconds),
                    style = MaterialTheme.typography.labelMedium,
                    color = clockColor
                )
            }
            Text(
                text = stringResource(
                    R.string.r2_study_clock_state,
                    stringResource(R.string.r2_study_pause),
                    bandLabel
                ),
                style = MaterialTheme.typography.labelMedium,
                color = clockColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * A genuine-looking Study question card with options. The card body is the
 * region that scrolls on the real screen (StudyScreen.kt:566-572), so it is
 * a [DemoScroll] viewport bounded by the card's weight; the footer lives
 * below the card, not inside it.
 */
@Composable
private fun StudyQuestionCard(scroll: DemoScroll, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .viewport(scroll)
                .padding(14.dp)
        ) {
            Text(
                stringResource(R.string.demo_study_scope_card_question),
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.height(8.dp))
            // This is Study's own multi-correct sample question, so its rows
            // carry square marks.
            DemoOptionRow(textRes = R.string.demo_study_scope_option_a)
            Spacer(Modifier.height(8.dp))
            DemoOptionRow(textRes = R.string.demo_study_scope_option_b)
            Spacer(Modifier.height(8.dp))
            DemoOptionRow(textRes = R.string.demo_study_scope_option_c)
            Spacer(Modifier.height(8.dp))
            DemoOptionRow(textRes = R.string.demo_study_scope_option_d)
        }
    }
}

/**
 * The fixed Simplified footer below the card: the inert Guess row above the
 * filled Check button (StudyScreen.kt:876-931), exactly as the real footer
 * draws them outside the scrolling card.
 */
@Composable
private fun StudyFooter(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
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
        Button(onClick = {}, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.check))
        }
    }
}

/**
 * One option row, styled exactly like Study's option row: the shared mark in
 * its 32 dp slot, bodyLarge option text, a 48 dp minimum height and an 8 dp
 * rounded background (StudyScreen.kt:1487-1516). No letters print on a Study
 * row.
 */
@Composable
private fun DemoOptionRow(textRes: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .heightIn(min = 48.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OptionMark(mark = "▢", color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * The overflow menu opened from the Study top bar.
 *
 * Drawn as a Card stand-in: the real menu is a DropdownMenu of
 * DropdownMenuItems that dismisses on an outside tap
 * (StudyScreen.kt:1160-1210).
 */
@Composable
private fun StudyOverflowMenu(targets: DemoTargets, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            Text(
                stringResource(R.string.of_study_scope),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .demoTarget(targets, TARGET_MENU_SCOPE)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
            Text(
                stringResource(R.string.suspend_action_bury),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
            Text(
                stringResource(R.string.suspend_action_suspend),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
            Text(
                stringResource(R.string.suspend_action_open_list),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}
