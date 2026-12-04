package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.mcqapp.R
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
 * toggle does not show a toast. This scene shows that save moment: the finger
 * taps the outline bookmark and it becomes filled.
 *
 * The scene uses the same icons and copy Study uses
 * ([Icons.Default.BookmarkBorder] / [Icons.Default.Bookmark], and
 * [R.string.bookmark_question]), drawn with the app's theme tokens so it reads
 * in light and dark, at every text size and in both languages. The stage it
 * sits in clears the semantics and carries the written description instead,
 * because an animation cannot be read.
 */
@Composable
internal fun StudyBookmarkDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    // The bookmark state of the question on screen. Study keeps this per
    // question; the scene only needs the one question it shows.
    var bookmarked by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the saved state, so a parked stage shows
            // what the toggle looks like once the question is bookmarked.
            bookmarked = true
            finger.hide()
        },
        script = {
            // One pass. The state resets at the top so a restart is identical
            // to the first run.
            bookmarked = false
            finger.hide()
            delay(700)
            // 1. The bookmark sits in the Study header beside the question.
            finger.show(targets.center(TARGET_BOOKMARK) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_BOOKMARK))
            finger.tap()
            // 2. The tap bookmarks the question: outline becomes filled.
            bookmarked = true
            delay(2200)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // The Study header: the bookmark toggle sits here, the same place
            // Study puts it, with "Done for now" beside it for context.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(modifier = Modifier.weight(1f))
                // The bookmark toggle, drawn like Study's: an icon button that
                // flips between the outline and the filled bookmark.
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

            // The question on screen, the one being bookmarked.
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .weight(1f)
            ) {
                Text(
                    stringResource(R.string.demo_study_bookmark_card_question),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
        finger.Draw()
    }
}
