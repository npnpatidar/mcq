package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.IndeterminateCheckBox
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.editor.ChemTemplates
import kotlinx.coroutines.delay

/** The structure cell chip that the learner opens for editing. */
private const val TARGET_CELL = "cell"

/** The per-cell menu button inside the editor. */
private const val TARGET_MENU = "menu"

/** The Structure option in the cell menu. */
private const val TARGET_STRUCTURE_OPTION = "structure-option"

/** The Insert button in the structure dialog. */
private const val TARGET_INSERT = "structure-insert"

/** The Done button that closes the cell editor. */
private const val TARGET_DONE = "done"

/**
 * Editing a rich table cell, played as a scene. The demo opens on the main
 * question editor screen (top bar, category, question, block list) with a
 * table block already visible. The learner taps a structure cell, uses the
 * cell menu to insert a structure, confirms it in the structure dialog, taps
 * Done, and the table shows the rich cell content. Real editor labels (cell
 * menu, structure dialog, token label) are used so the scene stays faithful to
 * the table-cell editor.
 *
 * The table block is drawn as the editor draws it: the dimensions plus the
 * row/column toolbar, and one chip per cell with no header row and no dividers.
 * The top bar carries only Back, the queue position and Prev/Next: Save and
 * Delete live in the bottom row.
 *
 * No WebView is used; the token is shown as a readable label, the same way the
 * editor's visual transformation presents it. The finger is theatre and never
 * dispatches a touch; the script drives the scene's own state.
 */
@Composable
internal fun RichTableCellDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var editorOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var structureDialogOpen by remember { mutableStateOf(false) }
    var structureInserted by remember { mutableStateOf(false) }
    val scroll = remember { DemoScroll() }
    val menuScroll = remember { DemoScroll() }
    // Root and cell-menu-button bounds, so the cell menu can hang below its
    // button as a popup instead of pushing the cell editor's content down.
    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var menuButtonBounds by remember { mutableStateOf(Rect.Zero) }
    val density = LocalDensity.current

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the main editor is visible with the table
            // block and the edited cell showing the inserted structure token.
            editorOpen = false
            menuOpen = false
            structureDialogOpen = false
            structureInserted = true
            finger.hide()
        },
        script = {
            editorOpen = false
            menuOpen = false
            structureDialogOpen = false
            structureInserted = false
            scroll.state.animateScrollTo(0)
            menuScroll.state.animateScrollTo(0)
            finger.hide()
            delay(700)
            // 1. Start on the main question editor screen. Point at the table
            //    cell that needs a structure.
            scroll.scrollToTarget(targets, TARGET_CELL)
            finger.show(targets.center(TARGET_CELL) + Offset(0f, 140f))
            delay(500)
            finger.moveTo(targets.center(TARGET_CELL))
            delay(350)
            // 2. Tap the structure cell to open it for editing.
            finger.tap()
            editorOpen = true
            delay(1000)
            // 3. Move to the cell menu button.
            finger.moveTo(targets.center(TARGET_MENU))
            delay(350)
            // 4. Open the cell menu.
            finger.tap()
            menuOpen = true
            delay(900)
            // 5. Scroll the Structure option into view inside the bounded
            //    menu, then move to it. It opens the structure dialog; the
            //    token only lands in the cell after Insert.
            finger.hide()
            menuScroll.scrollToTarget(targets, TARGET_STRUCTURE_OPTION)
            delay(200)
            finger.show(targets.center(TARGET_STRUCTURE_OPTION))
            delay(250)
            finger.moveTo(targets.center(TARGET_STRUCTURE_OPTION))
            delay(350)
            finger.tap()
            menuOpen = false
            structureDialogOpen = true
            delay(1000)
            // 6. Confirm the structure in the dialog.
            finger.moveTo(targets.center(TARGET_INSERT))
            delay(300)
            finger.tap()
            structureDialogOpen = false
            structureInserted = true
            delay(1000)
            // 7. Confirm the edit.
            finger.moveTo(targets.center(TARGET_DONE))
            delay(300)
            finger.tap()
            editorOpen = false
            delay(900)
            // 8. Point at the updated cell in the table.
            scroll.scrollToTarget(targets, TARGET_CELL)
            finger.moveTo(targets.center(TARGET_CELL))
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
                    // Category field, like the real editor. The category is
                    // this demo's own string: the rich_blocks card owns its own
                    // copy of the same value.
                    OutlinedTextField(
                        value = stringResource(R.string.demo_rich_table_cell_category),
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
                            value = stringResource(R.string.demo_rich_table_cell_question_text),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.text)) },
                            modifier = Modifier.fillMaxWidth(),
                            textStyle = MaterialTheme.typography.bodySmall,
                            minLines = 2
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    // Block 2: the table block already present in the editor.
                    BlockRow(
                        label = stringResource(R.string.block_label, 2, stringResource(R.string.table)),
                        blockNumber = 2,
                        showMoveUp = true,
                        showMoveDown = false
                    ) {
                        TableBlock(
                            structureInserted = structureInserted,
                            // The real active cell defaults to the last cell,
                            // so (2,2) carries the primary border from the
                            // start and keeps it after Done closes the editor.
                            cellSelected = true,
                            targets = targets
                        )
                    }

                    Spacer(Modifier.height(8.dp))

                    // The editor's real "Add block" button.
                    OutlinedButton(onClick = {}) {
                        Text(stringResource(R.string.add_block))
                    }

                    Spacer(Modifier.height(12.dp))

                    // Save and Delete live in the bottom row, as in the real
                    // editor — not as top-bar icons.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {},
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.save))
                        }
                        OutlinedButton(onClick = {}) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.delete_question)
                            )
                        }
                    }
                }
            }
        }

        // The cell editor opens over the main editor, like the real dialog.
        if (editorOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .padding(horizontal = 10.dp, vertical = 20.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                CellEditorCard(
                    structureInserted = structureInserted,
                    targets = targets,
                    onMenuButtonBounds = { menuButtonBounds = it }
                )
            }
        }

        // The cell menu hangs below its MoreVert button as a popup, anchored
        // by measured bounds, exactly as the real DropdownMenu does — it
        // overlays the cell editor instead of pushing its content down.
        if (menuOpen && editorOpen && !structureDialogOpen && menuButtonBounds != Rect.Zero) {
            val belowButtonPx = menuButtonBounds.bottom - rootBounds.top
            // The menu cannot hang past the stage's bottom (or top): its
            // height is bounded by the space the button leaves on the side
            // it hangs, and its rows scroll inside that bound — the real
            // cell-menu popup has its own max height and internal scroll.
            // It flips above the button when the space above fits better
            // than the space below (large font / the 260 dp stage floor),
            // otherwise it hangs below capped to the remaining space.
            val remainingBelowPx = (rootBounds.bottom - menuButtonBounds.bottom).coerceAtLeast(0f)
            val remainingAbovePx = (menuButtonBounds.top - rootBounds.top).coerceAtLeast(0f)
            val flipAbove = remainingAbovePx > remainingBelowPx
            val maxMenuHeightPx = if (flipAbove) remainingAbovePx else remainingBelowPx
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = 12.dp,
                        end = 12.dp,
                        top = if (flipAbove) 0.dp else with(density) { belowButtonPx.toDp() },
                        bottom = if (flipAbove) {
                            with(density) { (rootBounds.bottom - menuButtonBounds.top).toDp() }
                        } else {
                            0.dp
                        }
                    )
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = if (flipAbove) Alignment.BottomEnd else Alignment.TopEnd
                ) {
                    CellMenuCard(
                        targets = targets,
                        scroll = menuScroll,
                        modifier = Modifier
                            .width(220.dp)
                            .heightIn(max = with(density) { maxMenuHeightPx.toDp() })
                    )
                }
            }
        }

        // The structure dialog opens over the cell editor, and the token only
        // lands in the cell after Insert is tapped.
        if (structureDialogOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f))
                    .padding(horizontal = 12.dp, vertical = 20.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                CellStructureDialogCard(targets = targets)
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
        // Save and Delete are not top-bar actions in the real editor.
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
 * The table block as the editor shows it: the dimensions and the row/column
 * toolbar, then one chip per cell. The structure cell is the demo target.
 */
@Composable
private fun TableBlock(
    structureInserted: Boolean,
    cellSelected: Boolean,
    targets: DemoTargets
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.table_dimensions, 2, 2),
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
                description = stringResource(R.string.table_remove_row_named, 2, 2)
            )
            TableToolbarIcon(
                imageVector = Icons.Default.AddBox,
                description = stringResource(R.string.table_add_column_named, 2)
            )
            TableToolbarIcon(
                imageVector = Icons.Default.IndeterminateCheckBox,
                description = stringResource(R.string.table_remove_column_named, 2, 2)
            )
        }
        Spacer(Modifier.height(4.dp))
        // One row per table row, one chip per cell, with the chip's 4 dp gap.
        // Hoisted so the chip and the field read the same value, and so the
        // values flow from one resolved local into the drawn text.
        val colNameLabel = stringResource(R.string.demo_rich_table_cell_col_name)
        val colStructureLabel = stringResource(R.string.demo_rich_table_cell_col_structure)
        val waterLabel = stringResource(R.string.demo_rich_table_cell_water)
        val cellTextLabel = stringResource(R.string.demo_rich_table_cell_cell_text)
        val structureTokenLabel = stringResource(R.string.chem_editor_cell_token_structure)
        // Insert writes the structure INTO the cell, so the cell keeps its own
        // text and gains the token: the real chip's preview is the text parts
        // followed by one token label per rich part (BlockListEditor.kt,
        // TableCellChip). Replacing the text with the token alone would show an
        // effect the editor never produces.
        val cellLabelText = if (structureInserted) "$cellTextLabel $structureTokenLabel" else cellTextLabel
        // The real chip speaks its position and its preview for a screen
        // reader, exactly as the editor's own cell chip does.
        val cellChipDescription = stringResource(
            R.string.table_cell_chip_cd,
            2,
            2,
            cellLabelText
        )
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TableCellChip(
                label = colNameLabel,
                selected = false,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            TableCellChip(
                label = colStructureLabel,
                selected = false,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TableCellChip(
                label = waterLabel,
                selected = false,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(4.dp))
            TableCellChip(
                label = cellLabelText,
                selected = cellSelected,
                chipDescription = cellChipDescription,
                modifier = Modifier
                    .weight(1f)
                    .demoTarget(targets, TARGET_CELL)
            )
        }
    }
}

/** One cell chip: the same component for every cell. The active cell is marked
 *  by its primary border only, never by a tint. */
@Composable
private fun TableCellChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    chipDescription: String? = null
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.semantics(mergeDescendants = true) {
            // The real chip replaces its text with its position and preview
            // for a screen reader (BlockListEditor.kt, TableCellChip).
            contentDescription = chipDescription ?: label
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

/**
 * A stand-in for the real cell editor dialog: the cell label as the dialog
 * title and again as the field's label, the token field, the per-cell menu and
 * Done, in a near-full-screen card like the real dialog.
 */
@Composable
private fun CellEditorCard(
    structureInserted: Boolean,
    targets: DemoTargets,
    onMenuButtonBounds: (Rect) -> Unit
) {
    val cellLabel = stringResource(R.string.table_cell_label, 2, 2)
    val tokenLabel = stringResource(R.string.chem_editor_cell_token_structure)
    // The cell text and the token label come from the same strings the chip
    // uses; they are hoisted so the field's value stays one expression that
    // flows into the field.
    val cellText = stringResource(R.string.demo_rich_table_cell_cell_text)
    val fieldValue = if (structureInserted) "$cellText $tokenLabel" else cellText
    Card(
        modifier = Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.92f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = cellLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                // The real dialog's close button, drawn unfocused: the
                // script closes through Done, never this button.
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(10.dp))

            // The cell field: a text field whose value carries the text and the
            // token, so the token reads as field content.
            OutlinedTextField(
                value = fieldValue,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                label = { Text(cellLabel) },
                trailingIcon = {
                    Box(
                        modifier = Modifier
                            .demoTarget(targets, TARGET_MENU)
                            .onGloballyPositioned { onMenuButtonBounds(it.boundsInRoot()) }
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(
                                R.string.chem_editor_cell_menu,
                                2,
                                2
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.weight(1f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_DONE)
                ) {
                    Text(stringResource(R.string.done))
                }
            }
        }
    }
}

/** The cell menu popup, mirroring the editor's insert/edit options. */
@Composable
private fun CellMenuCard(targets: DemoTargets, scroll: DemoScroll, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.viewport(scroll).padding(vertical = 4.dp)) {
            MenuRow(label = stringResource(R.string.chem_editor_cell_text))
            MenuRow(label = stringResource(R.string.chem_editor_cell_formula))
            MenuRow(label = stringResource(R.string.chem_editor_cell_image))
            MenuRow(
                label = stringResource(R.string.chem_editor_cell_structure),
                modifier = Modifier.demoTarget(targets, TARGET_STRUCTURE_OPTION)
            )
        }
    }
}

/**
 * The structure dialog, mirroring the real one: the same title, the same
 * template picker and SMILES/formula/caption/spoken fields, and Cancel/Insert.
 * The token is written into the cell only by Insert.
 */
@Composable
private fun CellStructureDialogCard(targets: DemoTargets) {
    // The real dialog seeds a new structure from the benzene template.
    val benzene = ChemTemplates.BENZENE.toElement()
    Card(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(0.82f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Text(
                text = stringResource(R.string.chem_editor_cell_structure_title, 2, 2),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            // The fields sub-scroll inside the dialog, as a real dialog's
            // overflowing content does; the title and actions stay fixed.
            val dialogScroll = remember { DemoScroll() }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .viewport(dialogScroll)
            ) {
                ChemFieldRow(
                    label = stringResource(R.string.chem_editor_template),
                    value = ChemTemplates.BENZENE.label,
                    showDropdown = true
                )
                Spacer(Modifier.height(4.dp))
                ChemFieldRow(
                    label = stringResource(R.string.chem_editor_smiles),
                    value = benzene.smiles
                )
                Spacer(Modifier.height(4.dp))
                ChemFieldRow(
                    label = stringResource(R.string.chem_editor_formula),
                    value = benzene.formula
                )
                Spacer(Modifier.height(4.dp))
                ChemFieldRow(
                    label = stringResource(R.string.chem_editor_caption),
                    value = benzene.caption
                )
                Spacer(Modifier.height(4.dp))
                ChemFieldRow(
                    label = stringResource(R.string.chem_editor_spoken),
                    value = benzene.spoken
                )
                Spacer(Modifier.height(8.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {}) {
                    Text(stringResource(R.string.cancel))
                }
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_INSERT)
                ) {
                    Text(stringResource(R.string.chem_editor_cell_insert))
                }
            }
        }
    }
}

/**
 * One read-only field of the structure dialog's chem source panel. Only the
 * Template field is an exposed dropdown and carries the arrow; SMILES,
 * formula, caption and spoken are plain fields, as the real editor draws them.
 */
@Composable
private fun ChemFieldRow(label: String, value: String, showDropdown: Boolean = false) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (showDropdown) {
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * One table toolbar icon, drawn at the real control's 48 dp touch target. The
 * script drives the block's state, so the icon carries no click; its name is
 * the real string, exactly as the editor's own action is.
 */
@Composable
private fun TableToolbarIcon(imageVector: ImageVector, description: String) {
    Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(imageVector = imageVector, contentDescription = description)
    }
}

/** A single plain row in the cell menu, as the real menu items are drawn. */
@Composable
private fun MenuRow(
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}