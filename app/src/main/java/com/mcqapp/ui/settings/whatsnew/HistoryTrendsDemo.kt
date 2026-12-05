package com.mcqapp.ui.settings.whatsnew

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay

/** The trend card the script highlights first. */
private const val TARGET_TREND = "trend"

/** The weakest row the script taps to open Study scoped to that category. */
private const val TARGET_WEAKEST = "weakest"

/**
 * History insights: trends, weakest categories, hardest questions, and resuming
 * from an attempt — played as a small scene.
 *
 * The History screen groups progress by trend, surfaces the weakest categories
 * and hardest questions, and lets you act on them: tap an attempt to open it
 * again, tap a weakest row to study just that category, and tap a hardest row
 * to retest a mistakes pool (not the one exact question). The scene starts on
 * the main History screen showing the trends and history list, highlights a
 * trend, scrolls down to the weakest/hardest rows, then taps the weakest row and
 * opens the Study screen scoped to that category.
 *
 * Drawn from the app's own composables and theme tokens so it reads in light and
 * dark, at every text size and in both languages. The stage that hosts it
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun HistoryTrendsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    var showStudyScope by remember { mutableStateOf(false) }
    // 0 = top (trends visible), 1 = trend highlighted, 2 = scrolled to weakest/hardest.
    var scrollStep by remember { mutableIntStateOf(0) }
    var trendHighlighted by remember { mutableStateOf(false) }

    val scrollOffset by animateDpAsState(
        targetValue = when (scrollStep) {
            0, 1 -> 0.dp
            2 -> (-170).dp
            else -> (-250).dp
        },
        label = "history-scroll"
    )

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the weakest row was opened as a scoped study.
            showStudyScope = true
            trendHighlighted = false
            scrollStep = 0
            finger.hide()
        },
        script = {
            // Reset to the main History screen so every pass starts the same way.
            showStudyScope = false
            trendHighlighted = false
            scrollStep = 0
            finger.hide()
            delay(900)

            // 1. Move to the trend card and highlight it.
            finger.show(targets.center(TARGET_TREND) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_TREND))
            trendHighlighted = true
            finger.tap()
            delay(1200)

            // 2. Scroll down to reveal weakest categories and hardest questions.
            finger.hide()
            scrollStep = 2
            delay(900)

            // 3. Move to the weakest category row.
            finger.show(targets.center(TARGET_WEAKEST) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_WEAKEST))
            delay(350)

            // 4. Tap the weakest category row to study it.
            finger.tap()
            showStudyScope = true
            delay(2600)
            finger.hide()
            delay(700)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        if (showStudyScope) {
            StudyScopedCue(Modifier.fillMaxSize())
        } else {
            HistoryOverview(
                targets = targets,
                scrollOffset = scrollOffset,
                trendHighlighted = trendHighlighted,
                modifier = Modifier.fillMaxSize()
            )
        }
        finger.Draw()
    }
}

/** The main History view: trends, weakest categories, hardest questions, attempts. */
@Composable
private fun HistoryOverview(
    targets: DemoTargets,
    scrollOffset: androidx.compose.ui.unit.Dp,
    trendHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Top bar, like the real History screen.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.history),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.QueryStats,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        HorizontalDivider()

        // Scrollable-feeling content (offset simulates scrolling).
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = scrollOffset)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SectionLabel(label = stringResource(R.string.trends))
            TrendCardDemo(
                highlighted = trendHighlighted,
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_TREND)
            )

            SectionLabel(label = stringResource(R.string.weakest_categories))
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_WEAKEST),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = stringResource(R.string.demo_history_trends_weakest_category),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.demo_history_trends_weakest_meta),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { 0.4f },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.r2_res_study_weakest_category),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            SectionLabel(label = stringResource(R.string.hardest_questions))
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = stringResource(R.string.demo_history_trends_hardest_question),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.demo_history_trends_hardest_meta),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.r2_res_retest_hardest_question),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            SectionLabel(label = stringResource(R.string.attempts))
            AttemptRowDemo()
        }
    }
}

/** A trend card that mirrors the real History trend row (title, scope/meta, latest + delta). */
@Composable
private fun TrendCardDemo(highlighted: Boolean, modifier: Modifier = Modifier) {
    val container = if (highlighted) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.demo_history_trends_trend_title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.demo_history_trends_trend_meta),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                // Small trend bars to make the "trend/chart area" visible at a glance.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    val bars = listOf(0.45f, 0.55f, 0.72f)
                    bars.forEachIndexed { index, value ->
                        val barColor = if (index == bars.lastIndex) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        }
                        Box(
                            modifier = Modifier
                                .width(10.dp)
                                .height((10 + (value * 18)).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(barColor)
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.demo_history_trends_trend_latest),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.demo_history_trends_trend_avg),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.demo_history_trends_trend_delta),
                    style = MaterialTheme.typography.labelSmall,
                    color = verdictColors().rising,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/** A sample attempt row, like the real History attempts list (tap to open again). */
@Composable
private fun AttemptRowDemo() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.demo_history_trends_attempt_title),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.demo_history_trends_attempt_meta),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.demo_history_trends_attempt_date),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "72%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.demo_history_trends_attempt_score),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold
    )
}

/** The result of tapping a weakest row: Study opened scoped to that category. */
@Composable
private fun StudyScopedCue(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.study),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.demo_history_trends_study_paper),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.QueryStats,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = stringResource(R.string.demo_history_trends_study_scope),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = stringResource(R.string.demo_history_trends_study_cue),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        Surface(
            tonalElevation = 1.dp,
            shape = MaterialTheme.shapes.medium
        ) {
            Text(
                text = stringResource(R.string.demo_history_trends_hardest_question),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(10.dp),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
