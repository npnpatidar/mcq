package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The Add block button that opens the block menu. */
private const val TARGET_ADD_BLOCK = "add-block"

/** The Formula option inside the block menu. */
private const val TARGET_FORMULA_OPTION = "formula-option"

/**
 * Adding a rich block in the editor, played as a scene. The editor's block menu
 * offers Text, Image, Table, Formula, and Chemistry. The learner opens the menu,
 * chooses Formula, and a formula block preview appears. The final frame holds
 * the preview so the outcome is readable at rest.
 *
 * No WebView is used; the preview is a simple, label-faithful representation
 * drawn with the app's theme tokens. The finger is theatre and never dispatches
 * a touch; the script drives the scene's own state.
 */
@Composable
internal fun RichBlocksDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var menuOpen by remember { mutableStateOf(false) }
    var formulaAdded by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the formula block was added and its preview
            // is visible.
            menuOpen = false
            formulaAdded = true
            finger.hide()
        },
        script = {
            menuOpen = false
            formulaAdded = false
            finger.hide()
            delay(700)
            // 1. Tap "Add block" to open the block menu.
            finger.show(targets.center(TARGET_ADD_BLOCK) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_ADD_BLOCK))
            finger.tap()
            menuOpen = true
            delay(1000)
            // 2. Choose "Formula" from the menu.
            finger.moveTo(targets.center(TARGET_FORMULA_OPTION))
            finger.tap()
            menuOpen = false
            formulaAdded = true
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
                text = stringResource(R.string.question),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))

            // The editor's "Add block" button, same label as the real menu.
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

            if (formulaAdded) {
                Spacer(Modifier.height(12.dp))
                FormulaPreviewCard()
            }

            Spacer(Modifier.weight(1f))
        }

        finger.Draw()
    }
}

/**
 * The block menu, mirroring the editor's Add block menu. It lists the real
 * options (Text, Image, Table, Formula, Chemistry); Formula is the one the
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
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            MenuOptionRow(label = stringResource(R.string.table))
            MenuOptionRow(
                label = stringResource(R.string.formula),
                modifier = Modifier.demoTarget(targets, TARGET_FORMULA_OPTION),
                emphasized = true
            )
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

/**
 * A simple formula block preview. It uses the real "Formula" label and shows a
 * readable formula; no WebView is needed to convey the outcome.
 */
@Composable
private fun FormulaPreviewCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = stringResource(R.string.formula),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surface
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.demo_rich_blocks_formula_preview),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}
