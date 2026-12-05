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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import kotlinx.coroutines.delay

/** The toggle that opens the jump grid in strict mode. */
private const val TARGET_TOGGLE = "jump-toggle"

/** A cell the finger points to, showing it is just a neutral number. */
private const val TARGET_CELL = "jump-cell-9"

/** Number of questions shown in the demo grid. */
private const val QUESTION_COUNT = 12

/** The question the demo is "on" (1-based) for the position label. */
private const val CURRENT_QUESTION = 5

/**
 * The strict-mode jump grid, played as a scene. In a strict exam the normal
 * palette would reveal which questions were answered or flagged, so it stays
 * hidden. A learner can still move around: the "Jump to question" toggle opens
 * a numbered grid where every cell is the same neutral colour. Only the
 * position is shown, never answered or flagged status.
 *
 * The scene opens that grid. The final frame leaves it open so a parked stage
 * shows the neutral grid, which is the whole point of the feature. Drawn with
 * the app's own theme tokens and real strings so it reads in light and dark, at
 * every text size and in both languages. The stage carries the written
 * description instead, because an animation cannot be read.
 */
@Composable
internal fun StrictJumpGridDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var showGrid by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the neutral grid is open.
            showGrid = true
            finger.hide()
        },
        script = {
            showGrid = false
            finger.hide()
            delay(700)
            // 1. Open the jump grid from the strict-mode toggle.
            finger.show(targets.center(TARGET_TOGGLE) + Offset(-120f, 90f))
            finger.moveTo(targets.center(TARGET_TOGGLE))
            finger.tap()
            showGrid = true
            delay(1200)
            // 2. Point to a cell: it is a neutral number, not a status colour.
            finger.moveTo(targets.center(TARGET_CELL))
            delay(2200)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = {},
                    modifier = Modifier.demoTarget(targets, TARGET_TOGGLE)
                ) {
                    Text(
                        text = stringResource(
                            if (showGrid) R.string.test_ux_jump_grid_hide
                            else R.string.test_ux_jump_grid
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(R.string.position_progress_text, CURRENT_QUESTION, QUESTION_COUNT),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (showGrid) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = stringResource(R.string.questions),
                            style = MaterialTheme.typography.labelLarge
                        )
                        Spacer(Modifier.height(8.dp))
                        val cellBg = MaterialTheme.colorScheme.surfaceVariant
                        val cellFg = MaterialTheme.colorScheme.onSurfaceVariant
                        // Four columns, three rows — all neutral, like strict mode.
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (rowStart in 0 until QUESTION_COUNT step 4) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (offset in 0 until 4) {
                                        val number = rowStart + offset + 1
                                        if (number <= QUESTION_COUNT) {
                                            val cellModifier = if (number == 9) {
                                                Modifier
                                                    .size(40.dp)
                                                    .demoTarget(targets, TARGET_CELL)
                                            } else {
                                                Modifier.size(40.dp)
                                            }
                                            Box(
                                                modifier = cellModifier.background(
                                                    cellBg,
                                                    RoundedCornerShape(8.dp)
                                                ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = number.toString(),
                                                    color = cellFg,
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                            }
                                        } else {
                                            Spacer(Modifier.size(40.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // A small stand-in for the question area so the closed state reads.
                Card(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(12.dp),
                        contentAlignment = Alignment.TopStart
                    ) {
                        Text(
                            text = stringResource(R.string.demo_strict_jump_grid_question),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        finger.Draw()
    }
}
