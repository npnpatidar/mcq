package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BookmarkRemove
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
import kotlinx.coroutines.delay

/** The bookmark toggle on the Browse question row. */
private const val TARGET_BROWSE_BOOKMARK = "browse-bookmark"

/** The bookmarked question row on the Bookmarks screen. */
private const val TARGET_BOOKMARK_ROW = "bookmark-row"

private enum class BookmarkBrowsePhase { BROWSE, BOOKMARKS, OPENED }

/**
 * Bookmarking from Browse and finding it on the Bookmarks screen, played as a
 * scene a script loops through.
 *
 * Browse shows a bookmark toggle on each question row (the same outline/filled
 * bookmark icons the real row uses). Tapping it saves the question; the
 * Bookmarks screen then lists that saved question, and tapping the row opens
 * it in context. The bookmark is shared per question, so the one saved in
 * Browse is the same one the Bookmarks screen shows.
 *
 * The scene uses the real icons and copy ([Icons.Default.BookmarkBorder] /
 * [Icons.Default.Bookmark] with [R.string.browse_add_bookmark] /
 * [R.string.browse_remove_bookmark] in Browse, and the Bookmarks list with
 * [R.string.bookmarks], [R.string.bookmark_provenance] and
 * [Icons.Default.BookmarkRemove]) drawn with the app's theme tokens, so it
 * reads in light and dark, at every text size and in both languages. The stage
 * it sits in clears the semantics and carries the written description instead,
 * because an animation cannot be read.
 */
@Composable
internal fun BookmarkBrowseDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var phase by remember { mutableStateOf(BookmarkBrowsePhase.BROWSE) }
    // The bookmark state of the question on the Browse row.
    var bookmarked by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the opened question, the end of the path
            // (Browse bookmark -> Bookmarks list -> open).
            phase = BookmarkBrowsePhase.OPENED
            bookmarked = true
            finger.hide()
        },
        script = {
            phase = BookmarkBrowsePhase.BROWSE
            bookmarked = false
            finger.hide()
            delay(700)
            // 1. In Browse, tap the bookmark icon on the question row.
            finger.show(targets.center(TARGET_BROWSE_BOOKMARK) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_BROWSE_BOOKMARK))
            finger.tap()
            // 2. The icon fills in: the question is bookmarked.
            bookmarked = true
            delay(900)
            // 3. Move to the Bookmarks screen, where the saved question is listed.
            phase = BookmarkBrowsePhase.BOOKMARKS
            finger.hide()
            delay(900)
            // 4. Tap the bookmarked question to open it.
            finger.show(targets.center(TARGET_BOOKMARK_ROW) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_BOOKMARK_ROW))
            finger.tap()
            phase = BookmarkBrowsePhase.OPENED
            delay(1800)
            finger.hide()
            delay(600)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        when (phase) {
            BookmarkBrowsePhase.BROWSE -> BrowseBookmarkPhase(bookmarked = bookmarked, targets = targets)
            BookmarkBrowsePhase.BOOKMARKS -> BookmarksListPhase(targets = targets)
            BookmarkBrowsePhase.OPENED -> OpenedBookmarkPhase()
        }
        finger.Draw()
    }
}

/** A compact Browse row with the bookmark toggle, faithful to the real row. */
@Composable
private fun BrowseBookmarkPhase(bookmarked: Boolean, targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.browse),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = stringResource(R.string.editor_index, 1),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(
                        text = stringResource(R.string.demo_bookmark_browse_card_question),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(8.dp))
                // The action row, like Browse's: the bookmark toggle sits here.
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .demoTarget(targets, TARGET_BROWSE_BOOKMARK),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (bookmarked) Icons.Default.Bookmark
                            else Icons.Default.BookmarkBorder,
                            contentDescription = stringResource(
                                if (bookmarked) R.string.browse_remove_bookmark
                                else R.string.browse_add_bookmark
                            ),
                            tint = if (bookmarked) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

/** The Bookmarks screen listing the saved question, faithful to the real list. */
@Composable
private fun BookmarksListPhase(targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = stringResource(R.string.bookmarks),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .demoTarget(targets, TARGET_BOOKMARK_ROW),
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
                        text = stringResource(R.string.demo_bookmark_browse_card_question),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(
                            R.string.bookmark_provenance,
                            stringResource(R.string.demo_bookmark_browse_paper_name)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                // Context only: the real button removes the bookmark.
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.BookmarkRemove,
                        contentDescription = stringResource(R.string.remove_bookmark),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** The opened question, the result of tapping a bookmark in the list. */
@Composable
private fun OpenedBookmarkPhase() {
    Column(modifier = Modifier.fillMaxSize()) {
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
            Text(
                text = stringResource(R.string.browse),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
        }
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .weight(1f),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = stringResource(R.string.demo_bookmark_browse_card_question),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.demo_bookmark_browse_opened_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
