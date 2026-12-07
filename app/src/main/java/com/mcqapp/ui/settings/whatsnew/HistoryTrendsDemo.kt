package com.mcqapp.ui.settings.whatsnew

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.ReportFamily
import com.mcqapp.domain.TestType
import com.mcqapp.ui.common.familyLabel
import com.mcqapp.ui.common.testTypeLabel
import com.mcqapp.ui.history.formatPercent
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
 * shows the Study screen it opens, scoped to that category.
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

            // 1. Move to the trend card and highlight it. The real trend card
            // has no tap, so the scene only marks it.
            finger.show(targets.center(TARGET_TREND) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_TREND))
            trendHighlighted = true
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
    scrollOffset: Dp,
    trendHighlighted: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Top bar, like the real History screen.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = stringResource(R.string.history),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.QueryStats,
                    contentDescription = stringResource(R.string.stats),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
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
            WeakestRowDemo(
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_WEAKEST)
            )

            SectionLabel(label = stringResource(R.string.hardest_questions))
            HardestRowDemo()

            SectionLabel(label = stringResource(R.string.attempts))
            AttemptRowDemo()
        }
    }
}

/** A trend card that mirrors the real History trend row (title, meta, attempts/best, latest + delta). */
@Composable
private fun TrendCardDemo(highlighted: Boolean, modifier: Modifier = Modifier) {
    val container = if (highlighted) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    // The meta line is built from the same pieces the real row uses: the family
    // label, the type line, the pool plural and the scope suffix.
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
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = familyLabel(ReportFamily.MOCK) + " · " + testTypeLabel(TestType.RANDOM) +
                        " · " + pluralStringResource(R.plurals.test_setup_pool_questions, 10, 10) +
                        " · " + stringResource(R.string.stats_trend_scope_whole),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.history_trend_attempts_best,
                        pluralStringResource(R.plurals.attempts_count, 3, 3),
                        formatPercent(72.0)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatPercent(72.0),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "▲ " + stringResource(R.string.test_ux_history_delta_line, "+", "12"),
                    style = MaterialTheme.typography.labelSmall,
                    color = verdictColors().rising,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * The weakest row, drawn like the real card: category title, mastery line and a
 * progress bar. The scoped-study action stays a TalkBack action label, as on the
 * real screen — it is never drawn as visible text.
 */
@Composable
private fun WeakestRowDemo(modifier: Modifier = Modifier) {
    val studyLabel = stringResource(R.string.r2_res_study_weakest_category)
    val masteryProgressLabel = stringResource(
        R.string.r2_res_mastery_progress,
        formatPercent(40.0)
    )
    val categoryTitle = stringResource(R.string.demo_history_trends_weakest_category)
    Card(
        modifier = modifier
            .clickable(
                onClickLabel = studyLabel,
                role = Role.Button,
                onClick = {}
            )
            .semantics(mergeDescendants = true) {
                contentDescription = masteryProgressLabel
                stateDescription = categoryTitle
            },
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
                text = stringResource(
                    R.string.history_mastery_line,
                    stringResource(R.string.demo_history_trends_weakest_paper),
                    formatPercent(40.0),
                    2,
                    5
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { 0.4f },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * The hardest row, drawn like the real card: the question and its wrong/skipped
 * line. The mistakes-retest action stays a TalkBack action label.
 */
@Composable
private fun HardestRowDemo(modifier: Modifier = Modifier) {
    val retestLabel = stringResource(R.string.r2_res_retest_hardest_question)
    val questionText = stringResource(R.string.demo_history_trends_hardest_question)
    Card(
        modifier = modifier
            .clickable(
                onClickLabel = retestLabel,
                role = Role.Button,
                onClick = {}
            )
            .semantics(mergeDescendants = true) {
                contentDescription = retestLabel
                stateDescription = questionText
            },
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
                text = stringResource(
                    R.string.history_wrong_skipped_line,
                    formatPercent(70.0),
                    formatPercent(10.0),
                    10
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** A sample attempt row, like the real History attempts list (tap to open again). */
@Composable
private fun AttemptRowDemo(modifier: Modifier = Modifier) {
    val openLabel = stringResource(R.string.r2_res_open_attempt)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = openLabel,
                role = Role.Button,
                onClick = {}
            ),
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
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = familyLabel(ReportFamily.PRACTICE) + " · " +
                        stringResource(R.string.report_type_fixed_panel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = stringResource(R.string.demo_history_trends_attempt_date),
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatPercent(72.0),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(
                        R.string.history_correct_line,
                        18,
                        25
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** A section header, styled like the real History screen. */
@Composable
private fun SectionLabel(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold
    )
}

/** The result of tapping a weakest row: the Study screen, opened scoped to that category. */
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
            // The real Study header's title column: the paper title and the
            // scope label under it (StudyScreen.kt:1104-1140). Study's top bar
            // carries no "Study" title — R.string.study is the Library paper
            // card's action label — so the paper title takes the title slot and
            // the scoped category name sits under it, exactly as a Study screen
            // opened on one category reads.
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.demo_history_trends_study_paper),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.demo_history_trends_study_scope),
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