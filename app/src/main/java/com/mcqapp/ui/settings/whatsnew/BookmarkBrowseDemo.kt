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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
 * reads in light and dark, at every text size and in both languages. Both top
 * bars mirror the real screens in their normal state: icon-only actions whose
 * labels survive only as content descriptions (Add, Duplicates and Select on
 * Browse; Study, Select and Share on Bookmarks). The stage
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
            // 1. Start on the main Browse screen (full list) with the question unbookmarked.
            phase = BookmarkBrowsePhase.BROWSE
            bookmarked = false
            finger.hide()
            delay(900)
            // 2. Move to the bookmark icon on the question row in Browse.
            finger.show(targets.center(TARGET_BROWSE_BOOKMARK) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_BROWSE_BOOKMARK))
            delay(200)
            // 3. Tap the bookmark icon to save the question.
            finger.tap()
            bookmarked = true
            delay(1100)
            // 4. Leave Browse and open the Bookmarks screen.
            finger.hide()
            delay(500)
            phase = BookmarkBrowsePhase.BOOKMARKS
            delay(1000)
            // 5. Move to the saved question in the Bookmarks list.
            finger.show(targets.center(TARGET_BOOKMARK_ROW) + Offset(0f, 140f))
            delay(250)
            finger.moveTo(targets.center(TARGET_BOOKMARK_ROW))
            delay(200)
            // 6. Tap it to open the question in context.
            finger.tap()
            phase = BookmarkBrowsePhase.OPENED
            delay(2000)
            finger.hide()
            delay(700)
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

/** A genuine-looking Browse screen: top bar, search, and a list of question rows. */
@Composable
private fun BrowseBookmarkPhase(bookmarked: Boolean, targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Browse top bar, like the real screen in its normal (non-selection)
        // state: back, title, and the icon-only Add / Duplicates / Select
        // actions. There is no overflow icon here — that belongs to selection
        // mode — and every label travels as a content description.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(8.dp).size(24.dp)
            )
            Text(
                text = stringResource(R.string.browse),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.add_question),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp).size(24.dp)
            )
            Icon(
                imageVector = Icons.Default.CopyAll,
                contentDescription = stringResource(R.string.duplicates_title),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp).size(24.dp)
            )
            Icon(
                imageVector = Icons.Default.Checklist,
                contentDescription = stringResource(R.string.select),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp).size(24.dp)
            )
        }

        // Search field, like Browse's real search (visual only in the demo).
        OutlinedTextField(
            value = "",
            onValueChange = {},
            readOnly = true,
            label = {
                Text(
                    text = stringResource(R.string.search_text_tags_options),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null
                )
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                disabledLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            enabled = false
        )

        Spacer(Modifier.height(8.dp))

        // A small full list: the target question row sits in the main Browse list.
        BrowseQuestionRow(
            index = 1,
            questionRes = R.string.demo_bookmark_browse_card_question,
            bookmarked = bookmarked,
            targets = targets,
            showTarget = true
        )

        BrowseQuestionRow(
            index = 2,
            questionRes = R.string.demo_bookmark_browse_card_question,
            bookmarked = false,
            targets = targets,
            showTarget = false,
            muted = true
        )
    }
}

/** The target Browse question row with the real bookmark toggle. */
@Composable
private fun BrowseQuestionRow(
    index: Int,
    questionRes: Int,
    bookmarked: Boolean,
    targets: DemoTargets,
    showTarget: Boolean,
    muted: Boolean = false
) {
    val tint = if (muted) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = stringResource(R.string.editor_index, index),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = stringResource(questionRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(10.dp))
            // The action row, like Browse's: move/edit/move-to-position/bookmark/delete.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.KeyboardArrowUp,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.padding(start = 8.dp).size(20.dp)
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.padding(start = 8.dp).size(20.dp)
                )
                Spacer(Modifier.weight(1f))
                // The real bookmark toggle: outline when not saved, filled when saved.
                val bookmarkModifier = if (showTarget) {
                    Modifier.size(40.dp).demoTarget(targets, TARGET_BROWSE_BOOKMARK)
                } else {
                    Modifier.size(40.dp)
                }
                Box(
                    modifier = bookmarkModifier,
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (bookmarked) Icons.Default.Bookmark
                        else Icons.Default.BookmarkBorder,
                        contentDescription = if (showTarget) {
                            stringResource(
                                if (bookmarked) R.string.browse_remove_bookmark
                                else R.string.browse_add_bookmark
                            )
                        } else {
                            null
                        },
                        tint = if (bookmarked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            tint
                        }
                    )
                }
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

/** The Bookmarks screen listing the saved question, faithful to the real list. */
@Composable
private fun BookmarksListPhase(targets: DemoTargets) {
    Column(modifier = Modifier.fillMaxSize()) {
        // Bookmarks top bar, like the real screen in its normal state: back,
        // title, and the icon-only Study / Select / Share actions. Study is a
        // play icon and Select a checklist — the same glyph Browse uses for
        // Select — and every label travels as a content description (the
        // Study string now reads just "Study").
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(8.dp).size(24.dp)
            )
            Text(
                text = stringResource(R.string.bookmarks),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = stringResource(R.string.bookmarks_study),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp).size(24.dp)
            )
            Icon(
                imageVector = Icons.Default.Checklist,
                contentDescription = stringResource(R.string.bookmarks_select),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp).size(24.dp)
            )
            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = stringResource(R.string.export_bookmarks),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp).size(24.dp)
            )
        }

        // The saved question row, like the real Bookmarks list row.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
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
                    Spacer(Modifier.height(4.dp))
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

/** The opened question in context, the result of tapping a bookmark in the list. */
@Composable
private fun OpenedBookmarkPhase() {
    Column(modifier = Modifier.fillMaxSize()) {
        // Opening a bookmark goes to Browse in context (browseRoute).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(8.dp).size(24.dp)
            )
            Text(
                text = stringResource(R.string.browse),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(
                        text = stringResource(R.string.editor_index, 2),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.demo_bookmark_browse_card_question),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(
                                R.string.bookmark_provenance,
                                stringResource(R.string.demo_bookmark_browse_paper_name)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = stringResource(R.string.browse_remove_bookmark),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.2f))
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.demo_bookmark_browse_opened_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}
