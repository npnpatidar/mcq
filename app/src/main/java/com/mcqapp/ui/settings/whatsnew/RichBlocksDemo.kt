package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.IndeterminateCheckBox
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Add block button that opens the block menu. */
private const val TARGET_ADD_BLOCK = "add-block"

/** The Table option inside the block menu. */
private const val TARGET_TABLE_OPTION = "table-option"

/** The inserted table block, so the finger can point at the result. */
private const val TARGET_TABLE_BLOCK = "table-block"

/**
 * Adding a rich block in the main question editor, played as a scene. The demo
 * opens on the editor screen itself (top bar, category, question, block list),
 * moves to the Add block control, opens the real block menu, chooses Table, and
 * shows the inserted table block in the editor. The final frame holds the
 * editor with the table block visible so the outcome is readable at rest.
 *
 * In the real editor the block menu hangs below the Add block button; this
 * scene stages it above the button instead, so it stays inside the fixed
 * stage — either way it is a popup that never pushes the form down, and the
 * form itself scrolls in its own viewport. Choosing Table inserts exactly
 * what the real editor inserts: a 1×1 table with one empty cell.
 *
 * No WebView is used; the editor chrome and the table are drawn with the app's
 * theme tokens. The finger is theatre and never dispatches a touch; the script
 * drives the scene's own state.
 */
@Composable
internal fun RichBlocksDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var menuOpen by remember { mutableStateOf(false) }
    var tableAdded by remember { mutableStateOf(false) }
    // Where the scene root and the Add block button sit in root coordinates, so
    // the menu can be anchored to the button instead of pushed in by a reserve
    // spacer: the button moves with the locale and the text size, and a fixed
    // offset would leave the menu floating away from it.
    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var addButtonBounds by remember { mutableStateOf(Rect.Zero) }
    val scroll = remember { DemoScroll() }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the table block was added to the editor and
            // is visible on the main question editor screen.
            menuOpen = false
            tableAdded = true
            finger.hide()
        },
        script = {
            menuOpen = false
            tableAdded = false
            scroll.state.animateScrollTo(0)
            finger.hide()
            delay(700)
            // 1. Start on the editor screen, then move to the Add block button.
            scroll.scrollToTarget(targets, TARGET_ADD_BLOCK)
            finger.show(targets.center(TARGET_ADD_BLOCK) + Offset(0f, 140f))
            delay(300)
            finger.moveTo(targets.center(TARGET_ADD_BLOCK))
            delay(350)
            // 2. Tap Add block to open the block menu.
            finger.tap()
            menuOpen = true
            delay(1000)
            // 3. Move to the Table option in the menu.
            finger.moveTo(targets.center(TARGET_TABLE_OPTION))
            delay(350)
            // 4. Choose Table. The menu closes and the table block appears.
            finger.tap()
            menuOpen = false
            tableAdded = true
            delay(900)
            // 5. Point at the inserted table block so the result is clear.
            scroll.scrollToTarget(targets, TARGET_TABLE_BLOCK)
            finger.moveTo(targets.center(TARGET_TABLE_BLOCK))
            delay(1400)
            finger.hide()
            delay(500)
        }
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .demoRoot(targets)
            .onGloballyPositioned { rootBounds = it.boundsInRoot() }
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                EditorTopBar()
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // The form body scrolls in its own viewport, as the real
                // editor's column does; the top bar stays fixed above it.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .viewport(scroll)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    // Category field, like the real editor: an exposed
                    // dropdown with a trailing arrow.
                    OutlinedTextField(
                        value = stringResource(R.string.demo_rich_blocks_category),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.category)) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodySmall
                    )

                    Spacer(Modifier.height(8.dp))

                    // With a category selected the real editor shows the
                    // passage picker under it ("Assign to passage").
                    OutlinedTextField(
                        value = stringResource(R.string.no_passage),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.assign_to_passage)) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.bodySmall
                    )

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.question),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))

                    // Block 1: the question text, with real block controls.
                    BlockRow(
                        label = stringResource(R.string.block_label, 1, stringResource(R.string.text)),
                        blockNumber = 1,
                        showMoveUp = false,
                        showMoveDown = true
                    ) {
                        OutlinedTextField(
                            value = stringResource(R.string.demo_rich_blocks_question_text),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.text)) },
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = MaterialTheme.typography.bodySmall,
                            minLines = 2
                        )
                    }

                    if (tableAdded) {
                        Spacer(Modifier.height(8.dp))
                        BlockRow(
                            label = stringResource(R.string.block_label, 2, stringResource(R.string.table)),
                            blockNumber = 2,
                            showMoveUp = true,
                            showMoveDown = false,
                            modifier = Modifier.demoTarget(targets, TARGET_TABLE_BLOCK)
                        ) {
                            InsertedTableBlock()
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // The editor's real "Add block" button, last in the form.
                    OutlinedButton(
                        onClick = {},
                        modifier = Modifier
                            .demoTarget(targets, TARGET_ADD_BLOCK)
                            .onGloballyPositioned { addButtonBounds = it.boundsInRoot() }
                    ) {
                        Text(stringResource(R.string.add_block))
                    }
                    // No reserve spacer: a popup covers the content above its
                    // anchor, it does not push the form down.
                }
            }
        }

        // The block menu as a popup card above the Add block button, anchored
        // to the button by measured bounds (the same arithmetic
        // Modifier.demoRoot uses for the finger): the menu's bottom is the
        // button's top, so the button stays visible and the menu never runs
        // past the bottom of the stage.
        if (menuOpen && addButtonBounds != Rect.Zero) {
            val aboveButtonPx = rootBounds.bottom - addButtonBounds.top
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        bottom = with(LocalDensity.current) { aboveButtonPx.toDp() }
                    )
            ) {
                AddBlockMenuCard(targets = targets)
            }
        }

        finger.Draw()
    }
}

/** A compact top app bar that mirrors the real question editor chrome. */
@Composable
private fun EditorTopBar() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = stringResource(R.string.back),
            modifier = Modifier.padding(10.dp).size(22.dp),
            tint = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = stringResource(R.string.edit_question_title),
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = stringResource(R.string.editor_queue_position, 1, 3),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.prev),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Text(
            text = stringResource(R.string.next),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        // Save and Delete are not top-bar actions in the real editor: the top
        // bar carries only Back, the queue position and Prev/Next.
    }
}

/**
 * One editor block row with the real control layout: a label on the left and
 * move up / move down / delete icons on the right, followed by the block body.
 */
@Composable
private fun BlockRow(
    label: String,
    blockNumber: Int,
    showMoveUp: Boolean,
    showMoveDown: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = Icons.Default.ArrowUpward,
                contentDescription = stringResource(R.string.move_block_up_named, blockNumber),
                modifier = Modifier.padding(6.dp).size(18.dp),
                tint = if (showMoveUp) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            )
            Icon(
                imageVector = Icons.Default.ArrowDownward,
                contentDescription = stringResource(R.string.move_block_down_named, blockNumber),
                modifier = Modifier.padding(6.dp).size(18.dp),
                tint = if (showMoveDown) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            )
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = stringResource(R.string.remove_block_named, blockNumber),
                modifier = Modifier.padding(6.dp).size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        content()
    }
}

/**
 * The block menu, mirroring the editor's Add block menu. It lists the real
 * options (Text, Image, Table, Formula, Chemistry); Table is the one the
 * script selects.
 */
@Composable
private fun AddBlockMenuCard(targets: DemoTargets) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            MenuOptionRow(label = stringResource(R.string.text))
            MenuOptionRow(label = stringResource(R.string.image))
            MenuOptionRow(
                label = stringResource(R.string.table),
                modifier = Modifier.demoTarget(targets, TARGET_TABLE_OPTION)
            )
            MenuOptionRow(label = stringResource(R.string.formula))
            MenuOptionRow(label = stringResource(R.string.chem_editor_block_label))
        }
    }
}

/** A single row in the block menu. */
@Composable
private fun MenuOptionRow(label: String, modifier: Modifier = Modifier) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

/**
 * The inserted table block, exactly as the real editor inserts it: a 1×1
 * table whose only cell is empty. The toolbar shows the dimensions and the
 * four row/column actions (remove-row/remove-column inert at 1×1, as the
 * real toolbar disables them), and the single chip reads "Empty cell".
 */
@Composable
private fun InsertedTableBlock() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.table_dimensions, 1, 1),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TableToolbarIcon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistAdd,
                description = stringResource(R.string.table_add_row_named, 2)
            )
            TableToolbarIcon(
                imageVector = Icons.Default.PlaylistRemove,
                description = stringResource(R.string.table_remove_row_named, 1, 2),
                alpha = 0.38f
            )
            TableToolbarIcon(
                imageVector = Icons.Default.AddBox,
                description = stringResource(R.string.table_add_column_named, 2)
            )
            TableToolbarIcon(
                imageVector = Icons.Default.IndeterminateCheckBox,
                description = stringResource(R.string.table_remove_column_named, 1, 2),
                alpha = 0.38f
            )
        }
        Spacer(Modifier.height(4.dp))
        TableCellChip(
            row = 1,
            col = 1,
            label = stringResource(R.string.table_cell_empty),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * One table toolbar icon, drawn at the real control's 48 dp touch target. The
 * script drives the block's state, so the icon carries no click; its name is
 * the real string, exactly as the editor's own action is. An inert action
 * (removing the only row/column) is drawn dimmed.
 */
@Composable
private fun TableToolbarIcon(imageVector: ImageVector, description: String, alpha: Float = 1f) {
    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(
            imageVector = imageVector,
            contentDescription = description,
            modifier = Modifier.alpha(alpha)
        )
    }
}

/**
 * One cell chip, the same component every cell uses.
 *
 * The chip speaks its position and its preview for a screen reader, exactly as
 * the editor's own cell chip names itself (BlockListEditor.kt:687-709): the
 * text alone says nothing about where in the table the cell sits.
 */
@Composable
private fun TableCellChip(row: Int, col: Int, label: String, modifier: Modifier = Modifier) {
    val emptyLabel = stringResource(R.string.table_cell_empty)
    val chipDescription = stringResource(
        R.string.table_cell_chip_cd,
        row,
        col,
        label.ifBlank { emptyLabel }
    )
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = chipDescription
        }
    ) {
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp)
        )
    }
}