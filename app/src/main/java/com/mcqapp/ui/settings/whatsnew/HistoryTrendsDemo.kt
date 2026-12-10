package com.mcqapp.ui.settings.whatsnew

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.ReportFamily
import com.mcqapp.domain.TestSnapshot
import com.mcqapp.domain.TestType
import com.mcqapp.domain.UnfinishedTest
import com.mcqapp.ui.common.UnfinishedTestCard
import com.mcqapp.ui.common.familyLabel
import com.mcqapp.ui.common.testTypeLabel
import com.mcqapp.ui.history.formatPercent
import com.mcqapp.ui.theme.verdictColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date

/** The unfinished-test card's Resume action, tapped first. */
private const val TARGET_RESUME = "history-resume"

/** The trend card the script highlights. */
private const val TARGET_TREND = "trend"

/** The weakest row the script taps to open Study scoped to that category. */
private const val TARGET_WEAKEST = "weakest"

/** The hardest row the script taps to start a mistakes retest. */
private const val TARGET_HARDEST = "hardest"

/** The attempt row the script taps to reopen its result. */
private const val TARGET_ATTEMPT = "attempt"

/** The sample saved test on the card, like the real History list's first item. */
private val SAMPLE_UNFINISHED_TEST = UnfinishedTest(
    snapshot = TestSnapshot(
        paperId = "demo-history-trends",
        categoryIds = emptyList(),
        testType = TestType.RANDOM.name,
        requestedCount = 10
    ),
    answeredCount = 4
)

/** The sample attempt's finish instant, formatted per locale like the real row. */
private val SAMPLE_ATTEMPT_MILLIS: Long = Calendar.getInstance().apply {
    set(2026, Calendar.DECEMBER, 5)
    set(Calendar.HOUR_OF_DAY, 10)
    set(Calendar.MINUTE, 30)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis

/** Which screen the scene shows: History, or a destination a tap opens. */
private enum class HistoryPhase { HISTORY, RESUMED, STUDY, MISTAKES, RESULTS }

/**
 * History resume, weak spots and trends, played as a scene in the real list's
 * order: the unfinished-test card first, then trends, weakest categories,
 * hardest questions and attempts. Every promised action is played — Resume
 * reopens the test, a weakest tap opens Study scoped to that category, a
 * hardest tap starts a mistakes retest, and an attempt tap reopens its
 * result — each as a header-and-sample-card stand-in for the destination
 * screen, then back to the list. The list scrolls in its own DemoScroll
 * region and the script scrolls each acted-on row into view before tapping.
 *
 * Drawn from the app's own composables and theme tokens so it reads in light
 * and dark, at every text size and in both languages. The stage that hosts it
 * carries the written description instead, because an animation cannot be read.
 */
@Composable
internal fun HistoryTrendsDemo(active: Boolean, modifier: Modifier = Modifier) {
    val finger = remember { DemoFinger() }
    val targets = remember { DemoTargets() }
    val scroll = remember { DemoScroll() }
    var phase by remember { mutableStateOf(HistoryPhase.HISTORY) }
    var trendHighlighted by remember { mutableStateOf(false) }

    DemoLoop(
        active = active,
        finalFrame = {
            // The explanatory frame: the weakest row opened as a scoped study.
            phase = HistoryPhase.STUDY
            trendHighlighted = false
            scroll.state.animateScrollTo(0)
            finger.hide()
        },
        script = {
            // Reset to the main History screen so every pass starts the same way.
            phase = HistoryPhase.HISTORY
            trendHighlighted = false
            scroll.state.animateScrollTo(0)
            finger.hide()
            delay(900)

            // 1. Resume the unfinished test at the top of the list.
            finger.hide()
            scroll.scrollToTarget(targets, TARGET_RESUME)
            delay(250)
            finger.show(targets.center(TARGET_RESUME) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_RESUME))
            delay(350)
            finger.tap()
            phase = HistoryPhase.RESUMED
            delay(2000)
            phase = HistoryPhase.HISTORY
            delay(500)

            // 2. Move to the trend card and highlight it. The real trend card
            // has no tap, so the scene only marks it.
            scroll.scrollToTarget(targets, TARGET_TREND)
            delay(250)
            finger.show(targets.center(TARGET_TREND) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_TREND))
            trendHighlighted = true
            delay(1200)

            // 3. Scroll to the weakest category row and tap it.
            finger.hide()
            scroll.scrollToTarget(targets, TARGET_WEAKEST)
            delay(250)
            finger.show(targets.center(TARGET_WEAKEST) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_WEAKEST))
            delay(350)
            finger.tap()
            phase = HistoryPhase.STUDY
            delay(2200)
            phase = HistoryPhase.HISTORY
            delay(500)

            // 4. Scroll to the hardest question row and tap it.
            finger.hide()
            scroll.scrollToTarget(targets, TARGET_HARDEST)
            delay(250)
            finger.show(targets.center(TARGET_HARDEST) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_HARDEST))
            delay(350)
            finger.tap()
            phase = HistoryPhase.MISTAKES
            delay(2200)
            phase = HistoryPhase.HISTORY
            delay(500)

            // 5. Scroll to the attempt row and tap it to reopen its result.
            finger.hide()
            scroll.scrollToTarget(targets, TARGET_ATTEMPT)
            delay(250)
            finger.show(targets.center(TARGET_ATTEMPT) + Offset(0f, 120f))
            finger.moveTo(targets.center(TARGET_ATTEMPT))
            delay(350)
            finger.tap()
            phase = HistoryPhase.RESULTS
            delay(2200)
            phase = HistoryPhase.HISTORY
            delay(600)
            finger.hide()
            delay(500)
        }
    )

    Box(modifier = modifier.fillMaxSize().demoRoot(targets)) {
        when (phase) {
            HistoryPhase.HISTORY -> HistoryOverview(
                targets = targets,
                scroll = scroll,
                trendHighlighted = trendHighlighted,
                modifier = Modifier.fillMaxSize()
            )
            HistoryPhase.RESUMED -> DestinationCue(
                questionRes = R.string.demo_history_trends_hardest_question,
                lineRes = R.string.demo_history_trends_resumed_line,
                modifier = Modifier.fillMaxSize()
            )
            HistoryPhase.STUDY -> DestinationCue(
                scopeRes = R.string.demo_history_trends_study_scope,
                questionRes = R.string.demo_history_trends_study_card_question,
                lineRes = R.string.demo_history_trends_study_cue,
                modifier = Modifier.fillMaxSize()
            )
            HistoryPhase.MISTAKES -> DestinationCue(
                questionRes = R.string.demo_history_trends_hardest_question,
                lineRes = R.string.demo_history_trends_mistakes_line,
                modifier = Modifier.fillMaxSize()
            )
            HistoryPhase.RESULTS -> ResultsCue(Modifier.fillMaxSize())
        }
        finger.Draw()
    }
}

/** The main History view: unfinished test, trends, weakest, hardest, attempts. */
@Composable
private fun HistoryOverview(
    targets: DemoTargets,
    scroll: DemoScroll,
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

        // The real list, in its own scroll region.
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .viewport(scroll)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // The unfinished-test card, the real first item. The invisible
            // strip over its right end registers the Resume button as the
            // finger's target; the card itself carries no modifier slot.
            Box(modifier = Modifier.fillMaxWidth()) {
                UnfinishedTestCard(saved = SAMPLE_UNFINISHED_TEST, onResume = {})
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .width(112.dp)
                        .fillMaxHeight()
                        .demoTarget(targets, TARGET_RESUME)
                )
            }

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
            HardestRowDemo(
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_HARDEST)
            )

            SectionLabel(label = stringResource(R.string.attempts))
            AttemptRowDemo(
                modifier = Modifier
                    .fillMaxWidth()
                    .demoTarget(targets, TARGET_ATTEMPT)
            )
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
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.demo_history_trends_trend_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = familyLabel(ReportFamily.MOCK) + " · " + testTypeLabel(TestType.RANDOM) +
                        " · " + pluralStringResource(R.plurals.test_setup_pool_questions, 10, 10) +
                        " · " + stringResource(R.string.stats_trend_scope_whole),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
        Column(modifier = Modifier.padding(16.dp)) {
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
        Column(modifier = Modifier.padding(16.dp)) {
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
    val attemptTitle = stringResource(R.string.demo_history_trends_attempt_title)
    val configuration = LocalConfiguration.current
    val attemptDate = remember(configuration) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", configuration.locales[0])
            .format(Date(SAMPLE_ATTEMPT_MILLIS))
    }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = openLabel,
                role = Role.Button,
                onClick = {}
            )
            .semantics {
                contentDescription = openLabel
                stateDescription = attemptTitle
            },
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = attemptTitle,
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = familyLabel(ReportFamily.PRACTICE) + " · " +
                        stringResource(R.string.report_type_fixed_panel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
                Text(
                    text = attemptDate,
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
        style = MaterialTheme.typography.titleSmall
    )
}

/**
 * A destination a tap opens, drawn as the real header shape plus one sample
 * card: the paper title in the title slot, and on Study the scoped category
 * under it. The card body carries the explanatory line; no banner card.
 */
@Composable
private fun DestinationCue(
    questionRes: Int,
    lineRes: Int,
    modifier: Modifier = Modifier,
    scopeRes: Int? = null
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DestinationHeader(scopeRes = scopeRes)
        Surface(
            tonalElevation = 1.dp,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(questionRes),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(lineRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The reopened attempt result: its score and the real correct-count line. */
@Composable
private fun ResultsCue(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DestinationHeader()
        Surface(
            tonalElevation = 1.dp,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = formatPercent(72.0),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.history_correct_line, 18, 25),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * The destination header: a back affordance, the paper title in the title
 * slot, and — on the scoped Study screen — the category name under it, which
 * is the Study header's own shape (paper title, scope label beneath).
 */
@Composable
private fun DestinationHeader(scopeRes: Int? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.demo_history_trends_study_paper),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (scopeRes != null) {
                Text(
                    text = stringResource(scopeRes),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
