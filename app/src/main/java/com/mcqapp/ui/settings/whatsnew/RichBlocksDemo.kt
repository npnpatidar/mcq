package com.mcqapp.ui.settings.whatsnew

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
 * No WebView is used; the editor chrome and the table preview are drawn with
 * the app's theme tokens. The finger is theatre and never dispatches a touch;
 * the script drives the scene's own state.
 */
@Composable
internal fun RichBlocksDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var menuOpen by remember { mutableStateOf(false) }
    var tableAdded by remember { mutableStateOf(false) }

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
            finger.hide()
            delay(700)
            // 1. Start on the editor screen, then move to the Add block button.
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
            finger.moveTo(targets.center(TARGET_TABLE_BLOCK))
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
                            showMoveUp = true,
                            showMoveDown = false,
                            modifier = Modifier.demoTarget(targets, TARGET_TABLE_BLOCK)
                        ) {
                            InsertedTablePreview()
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // The editor's real "Add block" button.
                    OutlinedButton(
                        onClick = {},
                        modifier = Modifier.demoTarget(targets, TARGET_ADD_BLOCK)
                    ) {
                        Text(stringResource(R.string.add_block))
                    }

                    if (menuOpen) {
                        Spacer(Modifier.height(4.dp))
                        AddBlockMenuCard(targets = targets)
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.preview),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    PreviewCard(tableAdded = tableAdded)
                }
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
private fun MenuOptionRow(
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

/** A small table preview shown inside the inserted table block. */
@Composable
private fun InsertedTablePreview() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column {
            TableRow(
                leftRes = R.string.demo_rich_blocks_table_header_a,
                rightRes = R.string.demo_rich_blocks_table_header_b,
                header = true
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TableRow(
                leftRes = R.string.demo_rich_blocks_table_row1_a,
                rightRes = R.string.demo_rich_blocks_table_row1_b,
                header = false
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TableRow(
                leftRes = R.string.demo_rich_blocks_table_row2_a,
                rightRes = R.string.demo_rich_blocks_table_row2_b,
                header = false
            )
        }
    }
}

@Composable
private fun TableRow(@StringRes leftRes: Int, @StringRes rightRes: Int, header: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (header) MaterialTheme.colorScheme.surfaceContainerLow
                else MaterialTheme.colorScheme.surface
            )
    ) {
        Text(
            text = stringResource(leftRes),
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal
        )
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(32.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )
        Text(
            text = stringResource(rightRes),
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

/** The editor preview card, showing the question and the inserted table. */
@Composable
private fun PreviewCard(tableAdded: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(R.string.demo_rich_blocks_question_text),
                style = MaterialTheme.typography.bodyMedium
            )
            if (tableAdded) {
                Spacer(Modifier.height(8.dp))
                InsertedTablePreview()
            }
        }
    }
}
