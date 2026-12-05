package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The structure cell chip that the learner opens for editing. */
private const val TARGET_CELL = "cell"

/** The per-cell menu button inside the editor. */
private const val TARGET_MENU = "menu"

/** The Structure option in the cell menu. */
private const val TARGET_STRUCTURE_OPTION = "structure-option"

/** The Done button that closes the cell editor. */
private const val TARGET_DONE = "done"

/**
 * Editing a rich table cell, played as a scene. The demo opens on the main
 * question editor screen (top bar, category, question, block list) with a
 * table block already visible. The learner taps a structure cell, uses the
 * cell menu to insert a structure token, confirms Done, and the table shows the
 * rich cell content. Real editor labels (cell menu, Structure, token label) are
 * used so the scene stays faithful to the table-cell editor.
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
    var structureInserted by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the main editor is visible with the table
            // block and the edited cell showing the inserted structure token.
            editorOpen = false
            menuOpen = false
            structureInserted = true
            finger.hide()
        },
        script = {
            editorOpen = false
            menuOpen = false
            structureInserted = false
            finger.hide()
            delay(700)
            // 1. Start on the main question editor screen. Point at the table
            //    cell that needs a structure.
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
            // 5. Move to the Structure option.
            finger.moveTo(targets.center(TARGET_STRUCTURE_OPTION))
            delay(350)
            // 6. Insert a structure token.
            finger.tap()
            menuOpen = false
            structureInserted = true
            delay(1000)
            // 7. Confirm the edit.
            finger.moveTo(targets.center(TARGET_DONE))
            delay(300)
            finger.tap()
            editorOpen = false
            delay(900)
            // 8. Point at the updated cell in the table.
            finger.moveTo(targets.center(TARGET_CELL))
            delay(1400)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                EditorTopBar()
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    // Category field, like the real editor.
                    OutlinedTextField(
                        value = stringResource(R.string.demo_rich_blocks_category),
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text(stringResource(R.string.category)) },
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
                        showMoveUp = true,
                        showMoveDown = false
                    ) {
                        TableBlock(
                            structureInserted = structureInserted,
                            cellSelected = editorOpen,
                            targets = targets
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {}) {
                        Text(stringResource(R.string.add_block))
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
                    .padding(horizontal = 10.dp, vertical = 24.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                CellEditorCard(
                    structureInserted = structureInserted,
                    menuOpen = menuOpen,
                    targets = targets
                )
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
        Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = stringResource(R.string.delete),
            modifier = Modifier.padding(8.dp).size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Icon(
            imageVector = Icons.Default.Check,
            contentDescription = stringResource(R.string.save),
            modifier = Modifier.padding(8.dp).size(22.dp),
            tint = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * One editor block row with the real control layout: a label on the left and
 * move up / move down / delete icons on the right, followed by the block body.
 */
@Composable
private fun BlockRow(
    label: String,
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
                contentDescription = null,
                modifier = Modifier.padding(6.dp).size(18.dp),
                tint = if (showMoveUp) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            )
            Icon(
                imageVector = Icons.Default.ArrowDownward,
                contentDescription = null,
                modifier = Modifier.padding(6.dp).size(18.dp),
                tint = if (showMoveDown) MaterialTheme.colorScheme.onSurfaceVariant
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            )
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = null,
                modifier = Modifier.padding(6.dp).size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        content()
    }
}

/**
 * The table block as the editor shows it: dimensions and a small grid of
 * tappable cells. The structure cell is the demo target.
 */
@Composable
private fun TableBlock(
    structureInserted: Boolean,
    cellSelected: Boolean,
    targets: DemoTargets
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.table_dimensions, 2, 2),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column {
                Row(modifier = Modifier.fillMaxWidth()) {
                    HeaderCell(
                        label = stringResource(R.string.demo_rich_table_cell_col_name),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    HeaderCell(
                        label = stringResource(R.string.demo_rich_table_cell_col_structure),
                        modifier = Modifier.weight(1f)
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(modifier = Modifier.fillMaxWidth()) {
                    DataCell(
                        label = stringResource(R.string.demo_rich_table_cell_water),
                        selected = false,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(40.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                    DataCell(
                        label = when {
                            structureInserted -> stringResource(R.string.chem_editor_cell_token_structure)
                            else -> stringResource(R.string.demo_rich_table_cell_cell_text)
                        },
                        selected = cellSelected || structureInserted,
                        modifier = Modifier
                            .weight(1f)
                            .demoTarget(targets, TARGET_CELL)
                    )
                }
            }
        }
    }
}

/** A header cell in the small demo table. */
@Composable
private fun HeaderCell(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** A data cell chip in the small demo table. */
@Composable
private fun DataCell(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .background(
                if (selected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surface
            )
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(
            text = label.ifBlank { stringResource(R.string.table_cell_empty) },
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * A compact stand-in for the real cell editor dialog. It shows the cell label,
 * a field with the token value, and the cell menu with the Structure option.
 */
@Composable
private fun CellEditorCard(
    structureInserted: Boolean,
    menuOpen: Boolean,
    targets: DemoTargets
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.table_cell_label, 2, 2),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.height(10.dp))

            // The cell field: plain text plus the structure token label, mirroring
            // how the editor shows one rich part as one token.
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.demo_rich_table_cell_cell_text),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (structureInserted) {
                            TokenLabel(text = stringResource(R.string.chem_editor_cell_token_structure))
                        }
                    }
                    Box(modifier = Modifier.demoTarget(targets, TARGET_MENU)) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.chem_editor_cell_menu, 2, 2),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }

            if (menuOpen) {
                Spacer(Modifier.height(6.dp))
                CellMenuCard(targets = targets)
            }

            Spacer(Modifier.height(8.dp))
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

/** A small token pill inside the field, standing in for the editor's token label. */
@Composable
private fun TokenLabel(text: String) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

/** The cell menu, mirroring the editor's insert/edit options. */
@Composable
private fun CellMenuCard(targets: DemoTargets) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            MenuRow(label = stringResource(R.string.chem_editor_cell_text))
            MenuRow(label = stringResource(R.string.chem_editor_cell_formula))
            MenuRow(label = stringResource(R.string.chem_editor_cell_image))
            MenuRow(
                label = stringResource(R.string.chem_editor_cell_structure),
                emphasized = true,
                modifier = Modifier.demoTarget(targets, TARGET_STRUCTURE_OPTION)
            )
        }
    }
}

/** A single row in the cell menu. */
@Composable
private fun MenuRow(
    label: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Normal,
            color = if (emphasized) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurface
            }
        )
    }
}
