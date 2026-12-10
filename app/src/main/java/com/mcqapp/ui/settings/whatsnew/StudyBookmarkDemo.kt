package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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

/** The bookmark toggle in the Study header: the only target the finger touches. */
private const val TARGET_BOOKMARK = "bookmark"

/**
 * The bookmark-in-study feature, played as a scene a script loops through.
 *
 * Study's header carries a bookmark toggle for the question on screen. Tapping
 * it saves the question (outline becomes filled) or removes the bookmark
 * (filled becomes outline). The bookmark is shared per question, so a question
 * saved here is the same bookmark Test mode and the bookmarks screen see; the
 * toggle does not show a toast. This scene shows that save moment on the main
 * Study screen: the finger taps the outline bookmark in the header and it
 * becomes filled.
 *
 * The scene uses the same icons and copy Study uses
 * ([Icons.Default.BookmarkBorder] / [Icons.Default.Bookmark], and
 * [R.string.bookmark_question]), drawn with the app's theme tokens so it reads
 * in light and dark, at every text size and in both languages. The stage it
 * sits in clears the semantics and carries the written description instead,
 * because an animation cannot be read.
 *
 * The footer drawn is Classic mode's Show answer (StudyScreen.kt:656-666):
 * this scene is drawn in Classic mode, stated here rather than implied, so
 * the footer is not mistaken for the default Simplified mode's Guess + Check.
 * The question-card body is a [DemoScroll] viewport, the region that scrolls
 * on the real screen; the header and the footer stay fixed.
 */
@Composable
internal fun StudyBookmarkDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val bodyScroll = remember { DemoScroll() }
    // The bookmark state of the question on screen. Study keeps this per
    // question; the scene only needs the one question it shows.
    var bookmarked by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the saved state, so a parked stage shows
            // the main Study screen with the question already bookmarked.
            bookmarked = true
            bodyScroll.state.scrollTo(0)
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            bookmarked = false
            bodyScroll.state.scrollTo(0)
            finger.hide()
            // Let the full Study screen settle before the finger moves.
            delay(1200)
            // 1. The bookmark sits in the Study header beside the question.
            finger.show(targets.center(TARGET_BOOKMARK) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_BOOKMARK))
            delay(250)
            finger.tap()
            // 2. The tap bookmarks the question: outline becomes filled. No toast.
            bookmarked = true
            delay(2600)
            finger.hide()
            delay(1000)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            StudyHeader(bookmarked = bookmarked, targets = targets)
            StudyQuestionCard(scroll = bodyScroll, modifier = Modifier.weight(1f))
            // The real Study screen keeps the main action reachable below the card.
            Button(
                onClick = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(stringResource(R.string.show_answer))
            }
        }
        finger.Draw()
    }
}

/**
 * The Study header, faithful to the real [StudyStickyHeader]: back, paper
 * title and scope, the overflow action, the bookmark toggle, and Done for now,
 * plus the session/clock row.
 */
@Composable
private fun StudyHeader(
    bookmarked: Boolean,
    targets: DemoTargets,
    modifier: Modifier = Modifier
) {
    val clockColor = MaterialTheme.colorScheme.onSurface

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // The back arrow is a plain 48 dp icon, not the real 48 dp IconButton:
            // a control that dispatches nothing would be flagged by the
            // accessibility guard, and this scene's subject is the bookmark.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    modifier = Modifier
                        .size(48.dp)
                        .padding(12.dp),
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.demo_study_bookmark_paper_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.demo_study_bookmark_scope),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = stringResource(R.string.suspend_card_actions),
                    modifier = Modifier
                        .size(48.dp)
                        .padding(12.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // The bookmark toggle: Study's is an IconButton that calls the
                // toggle and is disabled when no card is on screen. This scene
                // draws a non-focusable 48 dp Box instead, because a focusable
                // control that never fires is worse than a picture of one; the
                // icons and copy are Study's own.
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .demoTarget(targets, TARGET_BOOKMARK),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (bookmarked) Icons.Default.Bookmark
                        else Icons.Default.BookmarkBorder,
                        contentDescription = stringResource(R.string.bookmark_question),
                        tint = if (bookmarked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                // Context only: the real button ends the sitting. A scene draws
                // it rather than making it clickable.
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.done_for_now))
                }
            }

            // Stats row: session tally on the left, question clock on the right,
            // matching the real Study header's two-line layout.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.reviewed_this_session, 0),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 20.dp)
                            .padding(top = 2.dp)
                    )
                    Text(
                        text = pluralStringResource(R.plurals.session_elapsed_minutes, 0, 0),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Timer,
                            contentDescription = null,
                            tint = clockColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            // The real clock formats its seconds as m:ss, so an
                            // untouched card reads 0:00 (Dwell.format).
                            text = Dwell.format(0L),
                            color = clockColor,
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
                        color = clockColor,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** The question card on screen (q-sci-1), faithful to the real Study question card. */
@Composable
private fun StudyQuestionCard(scroll: DemoScroll, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .viewport(scroll)
                .padding(12.dp)
        ) {
            Text(
                text = stringResource(R.string.new_question),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.demo_study_bookmark_card_question),
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.height(4.dp))
            DemoOptionRow(R.string.demo_study_bookmark_option_a)
            DemoOptionRow(R.string.demo_study_bookmark_option_b)
            DemoOptionRow(R.string.demo_study_bookmark_option_c)
            DemoOptionRow(R.string.demo_study_bookmark_option_d)
        }
    }
}

/**
 * One option row, drawn like Study's multi-correct option: the shared square
 * mark in its 32 dp slot and bodyLarge option text after it, over the same 48 dp
 * minimum height Study uses (StudyScreen.kt:1505-1536, 1618-1625). The demo
 * shows the unanswered state (no selection, no verdict).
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
            modifier = Modifier.weight(1f)
        )
    }
}
