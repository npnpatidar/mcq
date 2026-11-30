package com.mcqapp.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.CardStateKind
import com.mcqapp.domain.ReviewGrade
import com.mcqapp.domain.stats.CardHistorySummary
import com.mcqapp.ui.stats.charts.formatPct
import com.mcqapp.ui.stats.charts.formatSeconds
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The per-card drill-down, Anki's Card Info: the question, its memory state
 * right now, and its full logged review history. A failed load keeps the
 * sheet up with an inline error and a Retry action instead of vanishing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CardInfoSheet(
    detail: StatsViewModel.CardDetail,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onStudy: () -> Unit,
    onRetest: () -> Unit
) {
    // The selected in-app locale drives month names, not the device default or
    // a hard-coded English (ST2). LocalConfiguration is configuration-aware, so
    // a language change re-reads it.
    val dateLocale = LocalConfiguration.current.locales[0]
    val dateTimeFormat = DateTimeFormatter.ofPattern("d MMM yy, HH:mm", dateLocale)
    val studySpoken = stringResource(R.string.stats_action_study_a11y)
    val retestSpoken = stringResource(R.string.stats_action_retest_a11y)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                detail.text ?: detail.questionId,
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.padding(top = 8.dp))
            val error = detail.error
            if (error != null) {
                Text(
                    stringResource(R.string.stats_card_detail_error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
                Spacer(Modifier.padding(top = 8.dp))
                Button(onClick = onRetry) {
                    Text(stringResource(R.string.retry))
                }
            } else {
                val state = detail.state
                if (state == null) {
                    Text(
                        stringResource(R.string.stats_no_schedule),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    StatLine(R.string.stats_state, stateLabel(state.state))
                    StatLine(R.string.stats_interval_label, "${state.intervalDays} d")
                    val dueLabel = when {
                        state.dueAt == 0L -> stringResource(R.string.stats_never)
                        else -> Instant.ofEpochMilli(state.dueAt).atZone(ZoneId.systemDefault())
                            .format(dateTimeFormat)
                    }
                    StatLine(R.string.stats_due_label, dueLabel)
                    StatLine(
                        R.string.stats_stability_label,
                        // FSRS-7: stability is the model's memory strength, not a
                        // delay. Printing it as "Xd" would claim a due date the
                        // interval column already carries.
                        state.stability.takeIf { it > 0.0 }
                            ?.let { "%.1f".format(Locale.ENGLISH, it) } ?: "—"
                    )
                    StatLine(
                        R.string.stats_stability_fast_label,
                        // The second trace, the one FSRS-7 added. Unknown (and so
                        // read by the scheduler as equal to the slow one) shows as
                        // a dash rather than as a fabricated number.
                        state.stabilityFast.takeIf { it > 0.0 }
                            ?.let { "%.1f".format(Locale.ENGLISH, it) } ?: "—"
                    )
                    StatLine(
                        R.string.stats_difficulty_label,
                        state.difficulty.takeIf { it > 0.0 }?.let { "%.1f".format(Locale.ENGLISH, it) } ?: "—"
                    )
                    StatLine(
                        R.string.stats_predicted,
                        // Rounded: 0.999 truncated to "99%", unlike every other
                        // percentage in the app (consolidated_bugs.md E13).
                        detail.retrievability?.let { "${Math.round(it * 100)}%" } ?: "—"
                    )
                    StatLine(R.string.stats_lapses, state.lapses.toString())
                    StatLine(R.string.stats_reviews_label, state.reviewCount.toString())
                }
                Spacer(Modifier.padding(top = 16.dp))
                Text(
                    stringResource(R.string.stats_history),
                    style = MaterialTheme.typography.titleSmall
                )
                // Plan §8.2: the headline figures come from the rows already
                // loaded for this sheet, not another query.
                val summary = CardHistorySummary.of(detail.history)
                if (summary.reviews > 0) {
                    StatLine(
                        R.string.stats_card_again_rate,
                        summary.againRate?.let { formatPct(it) } ?: "—"
                    )
                    StatLine(
                        R.string.stats_card_mean_time,
                        summary.meanSeconds?.let { formatSeconds(it) } ?: "—"
                    )
                }
                Spacer(Modifier.padding(top = 4.dp))
                if (detail.history.isEmpty()) {
                    Text(
                        stringResource(R.string.stats_no_history),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    detail.history.reversed().forEach { entry ->
                        HistoryRow(entry, dateTimeFormat)
                    }
                }
            }
            // The finding is only useful if the learner can act on it. Both
            // actions stay available on a failed load: the history query has
            // nothing to do with the paper the sheet is scoped to.
            Spacer(Modifier.padding(top = 16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onStudy,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stats-card-study")
                        .semantics { contentDescription = studySpoken }
                ) {
                    Text(stringResource(R.string.stats_action_study))
                }
                OutlinedButton(
                    onClick = onRetest,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stats-card-retest")
                        .semantics { contentDescription = retestSpoken }
                ) {
                    Text(stringResource(R.string.stats_action_retest))
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(entry: com.mcqapp.domain.stats.ReviewHistoryEntry, format: DateTimeFormatter) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                Instant.ofEpochMilli(entry.reviewedAt).atZone(ZoneId.systemDefault()).format(format),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                gradeLabel(entry.rating),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = gradeColor(entry.rating)
            )
        }
        Text(
            historyDetail(entry),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun gradeLabel(rating: Int): String = when (rating) {
    1 -> stringResource(R.string.grade_again)
    2 -> stringResource(R.string.grade_hard)
    3 -> stringResource(R.string.grade_good)
    4 -> stringResource(R.string.grade_easy)
    // Out-of-range ratings (corrupt or hand-edited rows) are unknown, not a
    // confident Easy (ST5).
    else -> stringResource(R.string.r2_stats_unknown_grade)
}

@Composable
private fun gradeColor(rating: Int): androidx.compose.ui.graphics.Color = when (rating) {
    1 -> MaterialTheme.colorScheme.error
    2 -> MaterialTheme.colorScheme.tertiary
    3 -> MaterialTheme.colorScheme.primary
    4 -> MaterialTheme.colorScheme.secondary
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** "6s · S 4.2 · D 5.0 · I 10d", from what the row recorded. */
internal fun historyDetail(entry: com.mcqapp.domain.stats.ReviewHistoryEntry): String = buildString {
    entry.elapsedSeconds?.let { append(it).append("s · ") }
    entry.stabilityAfter?.let { append("S ").append("%.1f".format(Locale.ENGLISH, it)).append(" · ") }
    entry.difficultyAfter?.let { append("D ").append("%.1f".format(Locale.ENGLISH, it)).append(" · ") }
    entry.intervalDaysAfter?.let { append("I ").append(it).append("d") }
}.trimEnd(' ', '·')

@Composable
private fun stateLabel(kind: CardStateKind): String = when (kind) {
    CardStateKind.NEW -> stringResource(R.string.stats_new_cards)
    CardStateKind.LEARNING -> stringResource(R.string.stats_learning)
    CardStateKind.REVIEW -> stringResource(R.string.stats_review_kind)
    CardStateKind.RELEARNING -> stringResource(R.string.stats_relearning)
}
