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
import com.mcqapp.ui.common.ScopeTrigger
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The bookmark toggle on the Browse question row. */
private const val TARGET_BROWSE_BOOKMARK = "browse-bookmark"

/** The bookmarked question row on the Bookmarks screen. */
private const val TARGET_BOOKMARK_ROW = "bookmark-row"

private enum class BookmarkBrowsePhase { BROWSE, BOOKMARKS, OPENED }

/** One option line of a Browse question row, with the correct one marked. */
private data class BookmarkOption(
    @androidx.annotation.StringRes val textRes: Int,
    val correct: Boolean
)

/** The options of the target Browse row (sample_paper.json: q-sci-1). */
private val TARGET_ROW_OPTIONS = listOf(
    BookmarkOption(R.string.demo_bookmark_browse_opt_a, correct = false),
    BookmarkOption(R.string.demo_bookmark_browse_opt_b, correct = false),
    BookmarkOption(R.string.demo_bookmark_browse_opt_c, correct = true),
    BookmarkOption(R.string.demo_bookmark_browse_opt_d, correct = false)
)

/** The rows the Bookmarks list holds: the saved question and one more. */
private val BOOKMARK_ROWS = listOf(
    R.string.demo_bookmark_browse_card_question,
    R.string.demo_bookmark_browse_card_question_2
)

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
                // The paper's own title, as the real bar shows it; the generic
                // browse_title string is only its fallback.
                text = stringResource(R.string.demo_bookmark_browse_paper_name),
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

        // A small full list: the target question row sits in the main Browse
        // list, and a second row keeps the list a list rather than a lone card.
        // The first row draws the real card in full; the second is the compact
        // row, so the scene still fits the stage.
        BrowseQuestionRow(
            index = 1,
            questionRes = R.string.demo_bookmark_browse_card_question,
            bookmarked = bookmarked,
            targets = targets,
            showTarget = true
        )

        BrowseQuestionRow(
            index = 2,
            questionRes = R.string.demo_bookmark_browse_card_question_2,
            bookmarked = false,
            targets = targets,
            showTarget = false,
            compact = true
        )
    }
}

/**
 * One Browse question row. The full card draws what the real question card
 * draws: its category title at the top, the index and the stem, the option
 * lines with their text and the correct/other glyph, and the row's actions
 * with the bookmark toggle. The compact row keeps the category, the index and
 * the stem, so a two-row scene still fits the stage.
 */
@Composable
private fun BrowseQuestionRow(
    index: Int,
    questionRes: Int,
    bookmarked: Boolean,
    targets: DemoTargets,
    showTarget: Boolean,
    compact: Boolean = false
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // The category title at the top of the card, in tertiary, as the
            // real question card starts.
            Text(
                text = stringResource(R.string.demo_bookmark_browse_category),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.editor_index, index),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text(
                    text = stringResource(questionRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!compact) {
                Spacer(Modifier.height(8.dp))
                TARGET_ROW_OPTIONS.forEach { option ->
                    Row(
                        modifier = Modifier.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (option.correct) "✓" else "○",
                            color = if (option.correct) verdictColors().correctBorder
                            else MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (option.correct) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.width(20.dp)
                        )
                        Text(
                            text = stringResource(option.textRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    FakeRowAction(Icons.Default.KeyboardArrowUp, R.string.move_up)
                    FakeRowAction(Icons.Default.KeyboardArrowDown, R.string.move_down)
                    FakeRowAction(Icons.Default.Edit, R.string.edit_question)
                    FakeRowAction(Icons.Default.KeyboardArrowDown, R.string.browse_move_to_position)
                    // The real bookmark toggle: outline when not saved, filled
                    // when saved. It is the row the finger taps.
                    val bookmarkModifier = if (showTarget) {
                        Modifier.size(40.dp).demoTarget(targets, TARGET_BROWSE_BOOKMARK)
                    } else {
                        Modifier.size(40.dp)
                    }
                    Box(modifier = bookmarkModifier, contentAlignment = Alignment.Center) {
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
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    FakeRowAction(Icons.Default.Delete, R.string.delete_question)
                }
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
        // Study string now reads just "Study"). Study is gated on the scope
        // holding bookmarks in a known paper, as the real screen gates it.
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
            if (BOOKMARK_ROWS.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.bookmarks_study),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp).size(24.dp)
                )
            }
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

        // The scope trigger the real list keeps above its rows, in every state:
        // a scope with no hits must still be changeable. Here the scope is the
        // whole library, so it reads "All papers".
        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            ScopeTrigger(
                paper = null,
                selectedCategoryIds = emptySet(),
                tag = "bookmark-browse-scope",
                onClick = {}
            )
        }

        Spacer(Modifier.height(8.dp))

        // The saved rows, like the real Bookmarks list rows: the question, the
        // paper it came from, and the remove action.
        BOOKMARK_ROWS.forEachIndexed { position, questionRes ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .then(
                        if (position == 0) {
                            Modifier.demoTarget(targets, TARGET_BOOKMARK_ROW)
                        } else {
                            Modifier
                        }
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
}

/** The opened question in context, the result of tapping a bookmark in the list. */
@Composable
private fun OpenedBookmarkPhase() {
    Column(modifier = Modifier.fillMaxSize()) {
        // Opening a bookmark goes to Browse in context (browseRoute), so the
        // bar is Browse's own: back, the paper's title, and the icon-only
        // Add / Duplicates / Select actions.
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
                text = stringResource(R.string.demo_bookmark_browse_paper_name),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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

        // The opened question, highlighted the way Browse highlights a
        // deep-linked row: the tertiary container and nothing else. The real
        // card draws no hint line of its own, so none is drawn here.
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.demo_bookmark_browse_category),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.editor_index, 1),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(
                        text = stringResource(R.string.demo_bookmark_browse_card_question),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                TARGET_ROW_OPTIONS.forEach { option ->
                    Row(
                        modifier = Modifier.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = if (option.correct) "✓" else "○",
                            color = if (option.correct) verdictColors().correctBorder
                            else MaterialTheme.colorScheme.onTertiaryContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (option.correct) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.width(20.dp)
                        )
                        Text(
                            text = stringResource(option.textRes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    FakeRowAction(Icons.Default.KeyboardArrowUp, R.string.move_up)
                    FakeRowAction(Icons.Default.KeyboardArrowDown, R.string.move_down)
                    FakeRowAction(Icons.Default.Edit, R.string.edit_question)
                    FakeRowAction(Icons.Default.KeyboardArrowDown, R.string.browse_move_to_position)
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = stringResource(R.string.browse_remove_bookmark),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp).padding(8.dp)
                    )
                    FakeRowAction(Icons.Default.Delete, R.string.delete_question)
                }
            }
        }
    }
}
