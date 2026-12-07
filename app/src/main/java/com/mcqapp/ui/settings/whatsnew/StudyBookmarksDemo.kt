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
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
 * that action. Everything is drawn with the app's own composables and theme
 * tokens, so it reads in light and
 * dark, at every text size and in both languages. The stage it sits in clears
 * the semantics and carries the written description instead, because an
 * animation cannot be read.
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
            // end of the path (Bookmarks -> tap Study -> Study).
            phase = StudyBookmarksPhase.STUDY
            finger.hide()
        },
        script = {
            // 1. Start on the main Bookmarks screen so the context is clear.
            phase = StudyBookmarksPhase.BOOKMARKS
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
            StudyBookmarksPhase.BOOKMARKS -> BookmarksScopePhase(targets = targets)
            StudyBookmarksPhase.STUDY -> StudyBookmarksStudyPhase()
        }
        finger.Draw()
    }
}

/** The main Bookmarks screen: top bar, scope trigger, and the bookmarked list. */
@Composable
private fun BookmarksScopePhase(targets: DemoTargets) {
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

        // The bookmarked-question list for this paper. Two different
        // questions, like a real list.
        BookmarkedRow(
            questionRes = R.string.demo_study_bookmarks_card_question,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(Modifier.height(8.dp))

        BookmarkedRow(
            questionRes = R.string.demo_study_bookmarks_question_two,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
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

/** Study open on the bookmarked question - the result of tapping Study. */
@Composable
private fun StudyBookmarksStudyPhase() {
    Column(modifier = Modifier.fillMaxSize()) {
        // Study top bar context: back, title, and the paper scope.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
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
            // The question is bookmarked; Study shows its bookmark state and
            // names the toggle with its own copy.
            Icon(
                imageVector = Icons.Default.Bookmark,
                contentDescription = stringResource(R.string.bookmark_question),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }

        // The bookmarked question shown in Study.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.demo_study_bookmarks_card_question),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                // No provenance line: bookmark_provenance is the Bookmarks list
                // row's copy and Study never draws it inside the question card
                // (StudyScreen.kt:1447-1536, BookmarksScreen.kt:600-625).
                Spacer(Modifier.height(16.dp))
                // Answer options, drawn like the real Study card.
                StudyOptionRow(textRes = R.string.demo_study_bookmarks_option_a)
                Spacer(Modifier.height(8.dp))
                StudyOptionRow(textRes = R.string.demo_study_bookmarks_option_b)
                Spacer(Modifier.height(8.dp))
                StudyOptionRow(textRes = R.string.demo_study_bookmarks_option_c)
                Spacer(Modifier.height(20.dp))
                // The check action: the real filled Button, like the Study footer.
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
        OptionMark(mark = "○", color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = stringResource(textRes),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
