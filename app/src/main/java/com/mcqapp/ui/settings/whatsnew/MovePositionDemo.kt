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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.mcqapp.ui.common.MatchInBulkBookmarkActions
import androidx.compose.material3.Surface
import kotlinx.coroutines.delay

/** The move-to-position action on the question row the learner taps. */
private const val TARGET_MOVE_TO_POSITION = "move-to-position"

/** The position field in the move-to-position dialog. */
private const val TARGET_POSITION_FIELD = "position-field"

/** The Apply button in the move-to-position dialog. */
private const val TARGET_CONFIRM_MOVE = "confirm-move"

/** A small row model for the demo: a stable id and its question text. */
private data class MoveDemoRow(val id: String, val labelRes: Int)

/** The starting order: question 3 is last, so moving it to position 1 is visible. */
private val START_ORDER = listOf(
    MoveDemoRow("q1", R.string.demo_move_position_q1),
    MoveDemoRow("q2", R.string.demo_move_position_q2),
    MoveDemoRow("q3", R.string.demo_move_position_q3)
)

/** The order after moving question 3 to position 1. */
private val MOVED_ORDER = listOf(
    MoveDemoRow("q3", R.string.demo_move_position_q3),
    MoveDemoRow("q1", R.string.demo_move_position_q1),
    MoveDemoRow("q2", R.string.demo_move_position_q2)
)

/**
 * Move a question to an exact position in Browse, played as a scene. The scene
 * starts on the main Browse screen (full list) showing a passage group with its
 * questions. The learner taps the real move-to-position row action on a
 * question, edits the position the dialog pre-fills with the question's
 * current position, and taps Apply; Browse then confirms the actual landing
 * position ("Moved to position 1"), because a request is clamped to the
 * reachable range inside the passage group. The passage header's own
 * up/down arrows reorder the whole passage block (shown on the header for
 * context, like the real screen).
 *
 * The scene shows the real dialog shape (title, reachable range, position field,
 * Cancel/Apply) and ends with the question at its moved position. The final
 * frame holds the reordered list so the outcome is readable at rest. The finger
 * is theatre and never dispatches a touch; the script drives the scene's own
 * state.
 */
@Composable
internal fun MovePositionDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var rows by remember { mutableStateOf(START_ORDER) }
    var showDialog by remember { mutableStateOf(false) }
    var positionText by remember { mutableStateOf("") }
    var showMoved by remember { mutableStateOf(false) }
    val scroll = remember { DemoScroll() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the move is done, so the Browse list shows
            // the question at its new position and the dialog is closed.
            rows = MOVED_ORDER
            showDialog = false
            positionText = "1"
            showMoved = false
            finger.hide()
        },
        script = {
            // 1. Start on the main Browse screen (full list), original order.
            rows = START_ORDER
            showDialog = false
            positionText = "3"
            showMoved = false
            scroll.state.animateScrollTo(0)
            finger.hide()
            delay(900)
            // 2. Scroll the last question's move action into view and move
            // to it (q3 starts last, below the header and its siblings).
            scroll.scrollToTarget(targets, TARGET_MOVE_TO_POSITION)
            finger.show(targets.center(TARGET_MOVE_TO_POSITION) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_MOVE_TO_POSITION))
            delay(200)
            // 3. Tap it to open the move-to-position dialog. Real Browse
            // pre-fills the field with the question's current 1-based
            // position, so the dialog opens showing "3" for this last row.
            finger.tap()
            showDialog = true
            positionText = "3"
            delay(900)
            // 4. Move to the position field and replace its pre-filled "3"
            // with position 1.
            finger.moveTo(targets.center(TARGET_POSITION_FIELD))
            delay(200)
            finger.tap()
            positionText = "1"
            delay(900)
            // 5. Move to Apply and confirm the move.
            finger.moveTo(targets.center(TARGET_CONFIRM_MOVE))
            delay(200)
            finger.tap()
            showDialog = false
            rows = MOVED_ORDER
            // Browse confirms the actual landing position (requests are
            // clamped to the reachable range), shown here for ~1.6 s.
            showMoved = true
            delay(1600)
            showMoved = false
            delay(400)
            // 6. Hold the reordered list so the result is readable.
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(modifier = Modifier.fillMaxSize()) {
            BrowseTopBar()
            // The bulk action above the sticky search row, as real Browse
            // keeps it: it covers the whole result set, here the passage's
            // three member rows.
            Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                MatchInBulkBookmarkActions(
                    total = 3,
                    allBookmarked = false,
                    busy = false,
                    onBookmarkAll = {},
                    onClearAll = {}
                )
            }
            Spacer(Modifier.height(6.dp))
            BrowseSearchField()
            Spacer(Modifier.height(6.dp))
            // The passage group scrolls in the list viewport under the fixed
            // chrome, as the real Browse LazyColumn does.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(scroll)
            ) {
                // The passage group as it appears in Browse: a header above
                // the first member only, an "In passage" label above the
                // later members, then the member rows in order.
                PassageHeader()
                rows.forEachIndexed { index, row ->
                    if (index > 0) {
                        Text(
                            text = stringResource(
                                R.string.in_passage_label,
                                stringResource(R.string.demo_move_position_passage_title)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(start = 12.dp, top = 4.dp)
                        )
                    }
                    QuestionRow(
                        position = index + 1,
                        textRes = row.labelRes,
                        canMoveUp = index > 0,
                        canMoveDown = index < rows.lastIndex,
                        // The action target sits on the row that starts last (q3),
                        // so the finger always taps the question being moved.
                        targets = if (row.id == "q3") targets else null
                    )
                }
            }
        }

        if (showMoved) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(10.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shape = MaterialTheme.shapes.small,
                shadowElevation = 4.dp
            ) {
                Text(
                    text = stringResource(R.string.browse_moved_to_position, 1),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                )
            }
        }

        if (showDialog) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
                contentAlignment = Alignment.Center
            ) {
                MoveToPositionDialog(
                    targets = targets,
                    positionText = positionText,
                    onPositionChange = { positionText = it }
                )
            }
        }

        finger.Draw()
    }
}

/** A genuine-looking Browse top bar (back, title, add, overflow). */
@Composable
private fun BrowseTopBar() {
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
            modifier = Modifier
                .padding(8.dp)
                .size(24.dp)
        )
        // The paper's own title, as the real bar shows it; the generic Browse
        // string is only the real screen's fallback.
        Text(
            text = stringResource(R.string.demo_move_position_paper_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        // Browse's normal-mode actions: Add, Duplicates and Select, icon only,
        // each named for TalkBack by its own string. MoreVert belongs to
        // selection mode, which this screen is not in.
        Icon(
            imageVector = Icons.Default.Add,
            contentDescription = stringResource(R.string.add_question),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(8.dp)
                .size(24.dp)
        )
        Icon(
            imageVector = Icons.Default.CopyAll,
            contentDescription = stringResource(R.string.duplicates_title),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(8.dp)
                .size(24.dp)
        )
        Icon(
            imageVector = Icons.Default.Checklist,
            contentDescription = stringResource(R.string.select),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(8.dp)
                .size(24.dp)
        )
    }
}

/** Browse's search row: the field (visual only) with the filter toggle beside it. */
@Composable
private fun BrowseSearchField() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
            modifier = Modifier.weight(1f),
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = MaterialTheme.colorScheme.onSurface,
                disabledBorderColor = MaterialTheme.colorScheme.outline,
                disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
            ),
            enabled = false
        )
        Spacer(Modifier.width(8.dp))
        Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(
                Icons.Default.KeyboardArrowDown,
                contentDescription = stringResource(R.string.r2_browse_show_filters),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** A passage header, mirroring Browse's passage block header with reorder arrows. */
@Composable
private fun PassageHeader() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.demo_move_position_passage_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // The passage header's own actions, drawn as stand-ins: the finger
            // is theatre, and a focusable button that does nothing reads as
            // broken. Edit opens the passage editor, and the two arrows move
            // the whole passage block, as Browse's header does.
            DrawnRowAction(Icons.Default.Edit, R.string.edit_passage)
            DrawnRowAction(Icons.Default.KeyboardArrowUp, R.string.move_passage_up)
            DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.move_passage_down)
        }
        Spacer(Modifier.height(4.dp))
        // The passage body the real header draws under its title row at the
        // same 12 dp inset, uncapped: the real ContentElements impose no
        // line limit, so the Hindi body wraps instead of ellipsising away.
        Text(
            text = stringResource(R.string.demo_move_position_passage_body),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
    }
}

/** One passage-header action, named for TalkBack by its own string. */
@Composable
private fun PassageHeaderAction(icon: ImageVector, @androidx.annotation.StringRes labelRes: Int) {
    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = icon,
            contentDescription = stringResource(labelRes),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** A simplified Browse question row with its position and action icons. */
@Composable
private fun QuestionRow(
    position: Int,
    textRes: Int,
    targets: DemoTargets?,
    canMoveUp: Boolean = true,
    canMoveDown: Boolean = true
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                // The row index is Browse's own "1." format, not a bare number.
                Text(
                    text = stringResource(R.string.editor_index, position),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .width(24.dp)
                        .padding(top = 1.dp)
                )
                Text(
                    text = stringResource(textRes),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(6.dp))
            // The real row action icons (reorder, edit, move-to-position,
            // bookmark, delete) so the move action sits in genuine context.
            // A passage member at its run edge cannot move outwards: the
            // outward arrow is drawn disabled (greyed), exactly as real
            // Browse draws canMoveUp/canMoveDown for the run edges.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DrawnRowAction(Icons.Default.KeyboardArrowUp, R.string.move_up, enabled = canMoveUp)
                DrawnRowAction(Icons.Default.KeyboardArrowDown, R.string.move_down, enabled = canMoveDown)
                DrawnRowAction(Icons.Default.Edit, R.string.edit_question)
                // The real move-to-position affordance (same icon and content
                // description as Browse's row action), and the one the finger
                // taps.
                val moveModifier = if (targets != null) {
                    Modifier.size(40.dp).demoTarget(targets, TARGET_MOVE_TO_POSITION)
                } else {
                    Modifier.size(40.dp)
                }
                Box(modifier = moveModifier, contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.browse_move_to_position),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DrawnRowAction(Icons.Default.BookmarkBorder, R.string.browse_add_bookmark)
                DrawnRowAction(Icons.Default.Delete, R.string.delete_question)
            }
        }
    }
}

/** The move-to-position dialog, mirroring Browse's real AlertDialog. */
@Composable
private fun MoveToPositionDialog(
    targets: DemoTargets,
    positionText: String,
    onPositionChange: (String) -> Unit
) {
    val rangeText = stringResource(R.string.browse_position_reachable_range, 1, 3)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp)) {
            Text(
                text = stringResource(R.string.browse_move_to_position_title),
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = rangeText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = positionText,
                onValueChange = onPositionChange,
                label = { Text(rangeText) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_POSITION_FIELD)
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_CONFIRM_MOVE)
                ) {
                    Text(stringResource(R.string.apply))
                }
            }
        }
    }
}
