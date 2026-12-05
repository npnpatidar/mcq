package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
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

/** The structure cell chip that the learner opens for editing. */
private const val TARGET_CELL = "cell"

/** The per-cell menu button inside the editor. */
private const val TARGET_MENU = "menu"

/** The Structure option in the cell menu. */
private const val TARGET_STRUCTURE_OPTION = "structure-option"

/**
 * Editing a rich table cell, played as a scene. The learner opens a table cell,
 * uses the cell menu to insert a structure token, and the cell shows the rich
 * content. Real editor labels (cell menu, Structure, token label) are used so
 * the scene stays faithful to the table-cell editor.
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
            // The explanatory frame: the structure token was inserted and the
            // rich cell is visible.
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
            // 1. Tap the structure cell to open it for editing.
            finger.show(targets.center(TARGET_CELL) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_CELL))
            finger.tap()
            editorOpen = true
            delay(900)
            // 2. Open the cell menu.
            finger.moveTo(targets.center(TARGET_MENU))
            finger.tap()
            menuOpen = true
            delay(900)
            // 3. Insert a structure token.
            finger.moveTo(targets.center(TARGET_STRUCTURE_OPTION))
            finger.tap()
            menuOpen = false
            structureInserted = true
            delay(1800)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = stringResource(R.string.table_dimensions, 2, 2),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))

            // A small table: header row plus the row being edited (q-chem-6
            // shape: a name and its structure).
            Row(modifier = Modifier.fillMaxWidth()) {
                HeaderCell(
                    label = stringResource(R.string.demo_rich_table_cell_col_name),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                HeaderCell(
                    label = stringResource(R.string.demo_rich_table_cell_col_structure),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                DataCell(
                    label = stringResource(R.string.demo_rich_table_cell_water),
                    selected = false,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                DataCell(
                    label = when {
                        structureInserted -> stringResource(R.string.chem_editor_cell_token_structure)
                        else -> stringResource(R.string.demo_rich_table_cell_water)
                    },
                    selected = editorOpen || structureInserted,
                    modifier = Modifier
                        .weight(1f)
                        .demoTarget(targets, TARGET_CELL)
                )
            }

            if (editorOpen) {
                Spacer(Modifier.height(12.dp))
                CellEditorCard(
                    structureInserted = structureInserted,
                    menuOpen = menuOpen,
                    targets = targets
                )
            }

            Spacer(Modifier.weight(1f))
        }

        finger.Draw()
    }
}

/** A header cell in the small demo table. */
@Composable
private fun HeaderCell(label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Text(
            text = label.ifBlank { stringResource(R.string.table_cell_empty) },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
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
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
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
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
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
                TextButton(onClick = {}) {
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
