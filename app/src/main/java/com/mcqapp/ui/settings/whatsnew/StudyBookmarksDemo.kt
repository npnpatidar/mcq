package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The "Study bookmarks" action on the Bookmarks screen. */
private const val TARGET_STUDY_BOOKMARKS = "study-bookmarks"

private enum class StudyBookmarksPhase { BOOKMARKS, STUDY }

/**
 * Studying bookmarked questions from the Bookmarks screen, played as a scene a
 * script loops through.
 *
 * The Bookmarks screen lists the questions a learner saved. From there they can
 * tap "Study bookmarks" to open a study session on those saved questions. The
 * sitting stays inside one paper (a study session's grades belong to one
 * paper), so the action studies that paper's bookmarked questions.
 *
 * The scene shows the Bookmarks screen with a paper scope and the real
 * "Study bookmarks" action ([R.string.bookmarks_study]). Tapping it opens Study
 * on a bookmarked question. The final frame rests on Study, the result of that
 * action. Everything is drawn with the app's own composables and theme tokens,
 * so it reads in light and dark, at every text size and in both languages. The
 * stage it sits in clears the semantics and carries the written description
 * instead, because an animation cannot be read.
 */
@Composable
internal fun StudyBookmarksDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var phase by remember { mutableStateOf(StudyBookmarksPhase.BOOKMARKS) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: Study open on a bookmarked question, the
            // end of the path (Bookmarks -> Study bookmarks -> Study).
            phase = StudyBookmarksPhase.STUDY
            finger.hide()
        },
        script = {
            phase = StudyBookmarksPhase.BOOKMARKS
            finger.hide()
            delay(700)
            // 1. On the Bookmarks screen, move to the "Study bookmarks" action.
            finger.show(targets.center(TARGET_STUDY_BOOKMARKS) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_STUDY_BOOKMARKS))
            finger.tap()
            // 2. Study opens on the bookmarked questions for this paper.
            phase = StudyBookmarksPhase.STUDY
            delay(2200)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        when (phase) {
            StudyBookmarksPhase.BOOKMARKS -> BookmarksScopePhase(targets = targets)
            StudyBookmarksPhase.STUDY -> StudyBookmarksStudyPhase()
        }
        finger.Draw()
    }
}

/** The Bookmarks screen: a scoped list with the "Study bookmarks" action. */
@Composable
private fun BookmarksScopePhase(targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Top bar, like Bookmarks: title with the "Study bookmarks" action.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.bookmarks),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = {},
                modifier = Modifier.demoTarget(targets, TARGET_STUDY_BOOKMARKS)
            ) {
                Text(stringResource(R.string.bookmarks_study))
            }
        }

        // The scope: this sitting is for one paper's bookmarks.
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Text(
                text = stringResource(R.string.demo_study_bookmarks_paper_name),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(8.dp))

        // A bookmarked question in this scope, for context.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = stringResource(R.string.demo_study_bookmarks_card_question),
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
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/** Study open on the bookmarked question - the result of "Study bookmarks". */
@Composable
private fun StudyBookmarksStudyPhase() {
    Column(modifier = Modifier.fillMaxSize()) {
        // Study top bar context.
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = stringResource(R.string.study),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.demo_study_bookmarks_paper_name),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // The bookmarked question shown in Study.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = stringResource(R.string.demo_study_bookmarks_card_question),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(12.dp))
                // A quiet cue that this is the study view (answer area).
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = stringResource(R.string.show_answer),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}
