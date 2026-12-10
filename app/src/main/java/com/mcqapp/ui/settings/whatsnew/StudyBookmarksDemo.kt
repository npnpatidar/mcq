package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.mcqapp.ui.study.OptionMark
import kotlinx.coroutines.delay

/** The icon-only Study action on the Bookmarks screen. */
private const val TARGET_STUDY_BOOKMARKS = "study-bookmarks"

private enum class StudyBookmarksPhase { BOOKMARKS, STUDY }

/**
 * Studying bookmarked questions from the Bookmarks screen, played as a scene a
 * script loops through.
 *
 * The Bookmarks screen lists the questions a learner saved. From there they can
 * tap the Study button to open a study session on those saved questions. The
 * sitting stays inside one paper (a study session's grades belong to one
 * paper), so the action studies that paper's bookmarked questions.
 *
 * The scene shows the real Bookmarks screen layout: top bar with the back
 * arrow, the "Bookmarks" title, and the actions (the real icon-only Study
 * button [R.string.bookmarks_study], the icon-only "Select" button, and
 * share) - then the scope trigger showing the chosen paper, then the
 * bookmarked-question list. Tapping Study opens Study on a bookmarked
 * question from that paper. The final frame rests on Study, the result of
 * that action, drawn with the full Study header (overflow, bookmark, Done for
 * now and the tally/clock row), the question's four options in the scrolling
 * card body, and the fixed Simplified footer below it. Each phase's body is a
 * [DemoScroll] viewport — the bookmark list on one screen, the card body on
 * the other; the bars and the footer stay fixed. Everything is drawn with
 * the app's own composables and theme
 * tokens, so it reads in light and
 * dark, at every text size and in both languages. The stage it sits in clears
 * the semantics and carries the written description instead, because an
 * animation cannot be read.
 */
@Composable
internal fun StudyBookmarksDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val bookmarksScroll = remember { DemoScroll() }
    val studyScroll = remember { DemoScroll() }
    var phase by remember { mutableStateOf(StudyBookmarksPhase.BOOKMARKS) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: Study open on a bookmarked question, the
            // end of the path (Bookmarks -> tap Study -> Study).
            phase = StudyBookmarksPhase.STUDY
            studyScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // 1. Start on the main Bookmarks screen so the context is clear.
            phase = StudyBookmarksPhase.BOOKMARKS
            bookmarksScroll.state.scrollTo(0)
            studyScroll.state.scrollTo(0)
            finger.hide()
            delay(900)
            // 2. Move to the real icon-only Study action in the top bar.
            finger.show(targets.center(TARGET_STUDY_BOOKMARKS) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_STUDY_BOOKMARKS))
            delay(150)
            finger.tap()
            // 3. Study opens on the bookmarked questions for this paper.
            phase = StudyBookmarksPhase.STUDY
            delay(2600)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        when (phase) {
            StudyBookmarksPhase.BOOKMARKS -> BookmarksScopePhase(
                targets = targets,
                scroll = bookmarksScroll
            )
            StudyBookmarksPhase.STUDY -> StudyBookmarksStudyPhase(scroll = studyScroll)
        }
        finger.Draw()
    }
}

/** The main Bookmarks screen: top bar, scope trigger, and the bookmarked list. */
@Composable
private fun BookmarksScopePhase(targets: DemoTargets, scroll: DemoScroll) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top bar, faithful to BookmarksScreen: back, title, and actions. The
        // icons are drawn as non-focusable 48 dp Boxes rather than the real
        // TopAppBar's IconButtons, because a focusable control that never fires
        // is worse than a picture of one; the icons, their content descriptions
        // and their order are the real screen's own.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back)
                )
            }
            Text(
                text = stringResource(R.string.bookmarks),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .demoTarget(targets, TARGET_STUDY_BOOKMARKS),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.bookmarks_study)
                )
            }
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Checklist,
                    contentDescription = stringResource(R.string.bookmarks_select)
                )
            }
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = stringResource(R.string.export_bookmarks)
                )
            }
        }

        // The scope trigger: this sitting is for one paper's bookmarks. Only the
        // scoped-to-one-paper branch is drawn — the real ScopeTrigger also shows
        // "All papers" with no paper and the category summary when categories
        // are ticked (ScopeSheet.kt:60-90, BookmarksScreen.kt:104-118).
        Button(
            onClick = {},
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = stringResource(R.string.demo_study_bookmarks_paper_name),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(8.dp))

        // The bookmarked-question list for this paper: the scrolling region,
        // like the real list. Two different questions, as in a real list.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .viewport(scroll)
                .padding(horizontal = 16.dp)
        ) {
            BookmarkedRow(
                questionRes = R.string.demo_study_bookmarks_card_question
            )

            Spacer(Modifier.height(8.dp))

            BookmarkedRow(
                questionRes = R.string.demo_study_bookmarks_question_two
            )
        }
    }
}

/**
 * One bookmarked question row, faithful to the Bookmarks list card: the
 * question, its provenance label, and the remove action. The remove icon sits
 * in a 48 dp box like the real row's touch target, and stays a non-focusable
 * picture rather than a dead IconButton (BookmarksScreen.kt:483-560).
 */
@Composable
private fun BookmarkedRow(questionRes: Int, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(questionRes),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.bookmark_provenance,
                        stringResource(R.string.demo_study_bookmarks_paper_name)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(4.dp))
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.BookmarkRemove,
                    contentDescription = stringResource(R.string.remove_bookmark),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Study open on the bookmarked question - the result of tapping Study. The
 * header is the full Study sticky header in miniature (back, paper title and
 * bookmarks scope, overflow, bookmark, Done for now, and the tally/clock
 * row), the card body scrolls, and the Simplified footer (inert Guess row
 * above Check) stays fixed below it, all as the real screen draws them.
 */
@Composable
private fun StudyBookmarksStudyPhase(scroll: DemoScroll) {
    Column(modifier = Modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            // The route opens with bookmarks = true, so Study's header
                            // shows the paper title and the bookmarks scope label —
                            // never the mode name and a paper subtitle
                            // (StudyScreen.kt:1113-1150, StudyViewModel.kt:655-657).
                            text = stringResource(R.string.demo_study_bookmarks_paper_name),
                            // titleSmall with the real header's weight, exactly as
                            // StudyScreen.kt:1119-1120 draws the paper title.
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.of_scope_bookmarks),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.suspend_card_actions),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // The question is bookmarked; Study shows its bookmark state
                    // in a 48 dp target and names the toggle with its own copy.
                    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = stringResource(R.string.bookmark_question),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    TextButton(onClick = {}) {
                        Text(stringResource(R.string.done_for_now))
                    }
                }

                // The tally/clock stats row, as the real header always draws it:
                // nothing reviewed yet, no minutes in, clock at 0:00 paused-neutral.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.reviewed_this_session, 0),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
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
                                imageVector = Icons.Default.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = Dwell.format(0L),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.r2_study_clock_state,
                                stringResource(R.string.r2_study_pause),
                                stringResource(R.string.r2_study_band_neutral)
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // The bookmarked question shown in Study, in the scrolling card body.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier
                    .viewport(scroll)
                    .padding(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.demo_study_bookmarks_card_question),
                    style = MaterialTheme.typography.bodyLarge
                )
                // No provenance line: bookmark_provenance is the Bookmarks list
                // row's copy and Study never draws it inside the question card
                // (StudyScreen.kt:1447-1536, BookmarksScreen.kt:600-625).
                Spacer(Modifier.height(16.dp))
                // All four answer options of q-sci-1, drawn like the real Study
                // card (square marks: this question is multi-correct).
                StudyOptionRow(textRes = R.string.demo_study_bookmarks_option_a)
                Spacer(Modifier.height(8.dp))
                StudyOptionRow(textRes = R.string.demo_study_bookmarks_option_b)
                Spacer(Modifier.height(8.dp))
                StudyOptionRow(textRes = R.string.demo_study_bookmarks_option_c)
                Spacer(Modifier.height(8.dp))
                StudyOptionRow(textRes = R.string.demo_study_bookmarks_option_d)
            }
        }

        // The fixed Simplified footer below the card: the inert Guess row
        // above Check (StudyScreen.kt:876-931).
        Column(
            modifier = Modifier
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
}
/**
 * One option row, drawn like Study's: the shared mark in its 32 dp slot and
 * bodyLarge text over a 48 dp minimum height with an 8 dp rounded background
 * (StudyScreen.kt:1505-1536, 1618-1625).
 */
@Composable
private fun StudyOptionRow(textRes: Int) {
    Row(
        modifier = Modifier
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
