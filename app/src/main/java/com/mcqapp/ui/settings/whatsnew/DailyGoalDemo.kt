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
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.DailyGoal
import com.mcqapp.ui.common.DailyGoalIndicator
import kotlinx.coroutines.delay

/** The progress gauge on the Statistics side of the scene. */
private const val TARGET_PROGRESS = "progress"

/** The daily-goal count row on the Settings side of the scene. */
private const val TARGET_GOAL_COUNT = "goal-count"

/** Reviews shown in the final, settled frame. */
private const val FINAL_REVIEWS = 12

/** Goal count shown in the scene. */
private const val GOAL_COUNT = 20

/**
 * The reporting-only daily goal, played as a scene. The goal shows today's
 * review count against a target on Statistics and Library, and the target is
 * set in Settings. It is a gauge only: it never limits Study or Tests.
 *
 * The scene shows both sides: the "x / y reviews today" indicator, and the
 * goal setting (on, with a target count). The script moves the finger from the
 * indicator to the goal setting, then holds the settled frame so a parked
 * stage still explains the feature. The finger is theatre and never dispatches
 * a touch; the script drives the scene's own state.
 */
@Composable
internal fun DailyGoalDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var reviews by remember { mutableIntStateOf(FINAL_REVIEWS) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the gauge and the setting both visible.
            reviews = FINAL_REVIEWS
            finger.hide()
        },
        script = {
            // Reset so every pass starts the same way.
            reviews = 8
            finger.hide()
            delay(700)
            // 1. Point to the "x / y reviews today" gauge on Statistics.
            finger.show(targets.center(TARGET_PROGRESS) + Offset(0f, 140f))
            finger.moveTo(targets.center(TARGET_PROGRESS))
            finger.tap()
            reviews = FINAL_REVIEWS
            delay(1400)
            // 2. Move to the goal setting that controls the target.
            finger.moveTo(targets.center(TARGET_GOAL_COUNT))
            delay(1400)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // The gauge as it appears on Statistics / Library (real composable,
            // real strings). The target marks the scene the finger points at.
            Box(modifier = Modifier.demoTarget(targets, TARGET_PROGRESS)) {
                DailyGoalIndicator(
                    progress = DailyGoal.Progress(
                        reviews = reviews,
                        count = GOAL_COUNT,
                        enabled = true
                    )
                )
            }

            // The goal setting as it appears in Settings (real strings).
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.daily_goal_title),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.daily_goal_switch_help),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(checked = true, onCheckedChange = null)
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .demoTarget(targets, TARGET_GOAL_COUNT),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.daily_goal_count_label),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = stringResource(R.string.daily_goal_count_help),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = GOAL_COUNT.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        finger.Draw()
    }
}
