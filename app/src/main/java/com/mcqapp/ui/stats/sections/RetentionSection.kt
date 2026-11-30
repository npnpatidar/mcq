package com.mcqapp.ui.stats.sections

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mcqapp.R
import com.mcqapp.domain.stats.Calibration
import com.mcqapp.domain.stats.CardReference
import com.mcqapp.domain.stats.GroupRetention
import com.mcqapp.domain.stats.IntervalBand
import com.mcqapp.domain.stats.RetentionData
import com.mcqapp.ui.stats.charts.CalibrationChart
import com.mcqapp.ui.stats.charts.ChartCard
import com.mcqapp.ui.stats.charts.ChartEmpty
import com.mcqapp.ui.stats.charts.ChartSubtitle
import com.mcqapp.ui.stats.charts.ChartTitle
import com.mcqapp.ui.stats.charts.LegendDot
import com.mcqapp.ui.stats.charts.LineChart
import com.mcqapp.ui.stats.charts.LineSeries
import com.mcqapp.ui.stats.charts.MeterBar
import com.mcqapp.ui.stats.charts.SMALL_BUCKET_REVIEWS
import com.mcqapp.ui.stats.charts.formatPct
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Tab 2: retention over time with the desired-retention reference, FSRS
 * calibration (predicted vs actual recall), and retention broken down by
 * paper/category and weekday.
 */
@Composable
internal fun RetentionSection(
    bundle: RetentionData,
    scopePaperId: String? = null,
    onOpenCard: (CardReference) -> Unit = {},
    onStudy: (StatsActionScope) -> Unit = {},
    onRetest: (StatsActionScope) -> Unit = {},
    /** Category bars carry titles, not ids; the caller resolves one from the card. */
    onStudyCategory: (CardReference) -> Unit = {},
    onRetestCategory: (CardReference) -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(contentType = "trend") { TrendCard(bundle) }
        // The predicted-vs-actual chart and its Brier summary survive every
        // rule: outcomes are still forecast and still observed, so the only
        // part that depends on Easy/Hard labels is the cut evidence inside.
        item(contentType = "calibration") {
            CalibrationCard(bundle = bundle)
        }
        // The answer-time pair is the stand-in while the clock is ignored: no
        // Easy or Hard label exists to calibrate, so the cuts come from dwells.
        // Under timed grading it stays only while the applied pair differs from
        // the suggested one — otherwise the instruction would point at a card
        // that disappears the moment the learner follows it.
        val dwellCuts = bundle.dwellSuggestion?.takeIf {
            !bundle.timeBasedGrading || it.changes
        }
        if (dwellCuts != null) {
            item(contentType = "dwell-cuts") {
                DwellCutsCard(suggestion = dwellCuts, timed = bundle.timeBasedGrading)
            }
        }
        if (bundle.groupRetention.isNotEmpty()) {
            item(contentType = "group-retention") {
                GroupRetentionCard(
                    bundle, scopePaperId, onOpenCard,
                    onStudy, onRetest, onStudyCategory, onRetestCategory
                )
            }
        }
        item(contentType = "interval") {
            IntervalCard(bundle, scopePaperId, onOpenCard, onStudy, onRetest)
        }
        if (bundle.tagRetention.isNotEmpty()) {
            item(contentType = "tag-retention") {
                SliceCard(
                    bundle.tagRetention, R.string.stats_by_tag, R.string.stats_by_tag_help,
                    "stats-tag-retention", scopePaperId, onOpenCard,
                    SliceKind.TAG, onStudy, onRetest, onStudyCategory, onRetestCategory
                )
            }
        }
        if (bundle.categoryRetention.isNotEmpty()) {
            item(contentType = "category-retention") {
                SliceCard(
                    bundle.categoryRetention, R.string.stats_by_category_all,
                    R.string.stats_by_category_all_help, "stats-category-retention",
                    scopePaperId, onOpenCard,
                    SliceKind.CATEGORY, onStudy, onRetest, onStudyCategory, onRetestCategory
                )
            }
        }
        item(contentType = "weekday") { WeekdayCard(bundle) }
    }
}

@Composable
private fun TrendCard(bundle: RetentionData) {
    val trend = bundle.retentionTrend
    val labels = trend.points.map { it.label }
    ChartCard(
        testTag = "stats-retention-trend",
        title = { ChartTitle(R.string.stats_retention_trend) },
        subtitle = { ChartSubtitle(R.string.stats_retention_trend_help) }
    ) {
        LineChart(
            labels = labels,
            series = listOf(
                LineSeries(
                    values = trend.points.map { it.value },
                    color = MaterialTheme.colorScheme.primary,
                    fill = true,
                    counts = trend.points.map { it.count },
                    deEmphasiseBelow = SMALL_BUCKET_REVIEWS
                ),
                LineSeries(
                    values = trend.rolling.map { it.value },
                    color = MaterialTheme.colorScheme.tertiary,
                    counts = trend.rolling.map { it.count }
                )
            ),
            fixedMax = 1.0,
            referenceLine = trend.desiredRetention,
            yLabel = { formatPct(it) },
            emptyText = { ChartEmpty(R.string.stats_no_data) }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendEntry(MaterialTheme.colorScheme.primary, R.string.stats_actual)
            LegendEntry(MaterialTheme.colorScheme.tertiary, R.string.stats_rolling)
            LegendEntry(
                MaterialTheme.colorScheme.onSurfaceVariant,
                R.string.stats_desired_retention
            )
        }
        Text(
            stringResource(R.string.stats_chart_small_buckets, SMALL_BUCKET_REVIEWS),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun LegendEntry(color: Color, @StringRes labelRes: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LegendDot(color)
        Text(
            stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The answer-time pair. This is not calibration: nothing is compared against
 * outcomes, and the card says so. It exists so that switching the rule off is
 * not the first time a number appears — the pair is picked from the dwells the
 * learner has already recorded. Under correctness-only it is the only pair on
 * offer, so it is always shown; under timed grading it stays only while it
 * still differs from the pair in force.
 */
@Composable
private fun DwellCutsCard(suggestion: Calibration.CutSuggestion, timed: Boolean) {
    ChartCard(
        testTag = "stats-dwell-cuts",
        title = { ChartTitle(R.string.stats_dwell_cuts) },
        subtitle = { ChartSubtitle(R.string.stats_dwell_cuts_help) }
    ) {
        val text = when {
            suggestion.status != Calibration.CutSuggestion.Status.FROM_TIMES ->
                notYetLine(suggestion)

            timed -> stringResource(
                R.string.stats_cuts_from_times_timed,
                suggestion.nextFast,
                suggestion.nextSlow,
                suggestion.evidence
            )

            suggestion.changes -> stringResource(
                R.string.stats_cuts_from_times,
                suggestion.nextFast,
                suggestion.nextSlow,
                suggestion.evidence
            )

            else -> stringResource(
                R.string.stats_cuts_from_times_same,
                suggestion.nextFast,
                suggestion.nextSlow,
                suggestion.evidence
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (suggestion.changes) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * The gate that actually failed, with its own constant. Quoting the row count
 * for every gate printed impossible lines like "250 of 200 correct answers"
 * whenever the card or day gate was the binding one.
 */
@Composable
private fun notYetLine(suggestion: Calibration.CutSuggestion): String =
    when (suggestion.blockingGate) {
        Calibration.CutSuggestion.Gate.CARDS -> stringResource(
            R.string.stats_cuts_from_times_not_yet_cards,
            suggestion.evidenceCards,
            Calibration.MIN_DWELL_CARDS
        )

        Calibration.CutSuggestion.Gate.DAYS -> stringResource(
            R.string.stats_cuts_from_times_not_yet_days,
            suggestion.evidenceDays,
            Calibration.MIN_DWELL_DAYS
        )

        // ROWS, and the unreachable "no gate named" case: the row gate is
        // checked first, so it is the honest default.
        else -> stringResource(
            R.string.stats_cuts_from_times_not_yet_rows,
            suggestion.evidence,
            Calibration.MIN_DWELL_ROWS
        )
    }

/**
 * The empty calibration card's line. Under timed grading an install can have
 * plenty of reviews and still no calibration sample, because a clock-tinted
 * row is not an objective right-or-wrong answer; the generic "needs cards with
 * a memory state" line then describes the wrong gate. Kept as a pure resource
 * choice so the branch is JVM-testable.
 */
@StringRes
internal fun calibrationEmptyRes(samples: Int, timeBasedGrading: Boolean): Int =
    if (samples == 0 && timeBasedGrading) {
        R.string.stats_calibration_empty_timed
    } else {
        R.string.stats_calibration_empty
    }

@Composable
private fun CalibrationCard(bundle: RetentionData) {
    val calibration = bundle.calibration
    ChartCard(
        testTag = "stats-calibration",
        title = { ChartTitle(R.string.stats_calibration) },
        subtitle = { ChartSubtitle(R.string.stats_calibration_help) }
    ) {
        Text(
            stringResource(R.string.stats_calibration_honest_note),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (calibration.samples == 0) {
            ChartEmpty(calibrationEmptyRes(calibration.samples, bundle.timeBasedGrading))
            return@ChartCard
        }
        CalibrationChart(
            points = calibration.bins.map { bin ->
                Triple(bin.predictedMean, bin.actualRate ?: 0.0, bin.count)
            }
        )
        Text(
            stringResource(
                R.string.stats_calibration_summary,
                formatPct(calibration.predictedMean ?: 0.0),
                formatPct(calibration.actualMean ?: 0.0),
                calibration.samples,
                (calibration.brier ?: 0.0).roundTo3()
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
        // The evidence window's own provenance. It says when the window began
        // and whether a parameter refit restarted it; it carries no raw epoch
        // millis and disappears entirely for a learner with no evidence yet.
        bundle.calibrationReport?.let { CalibrationEpochCaption(it) }
        // Only this part reads the grade labels; the chart above does not.
        if (bundle.timeBasedGrading) {
            bundle.calibrationReport?.let { report ->
                CalibrationEvidence(report = report, bundle = bundle)
            }
        }
    }
}

/**
 * The grade-level evidence (plan phase 2), inside the existing calibration
 * card: the per-grade table, the adjacent contrast with its interval, and the
 * honest "not enough evidence" lines. Deliberately plain text — the decision
 * this feeds is months away at normal volume, and the report must say so
 * rather than look like a dashboard that is failing.
 */
@Composable
private fun CalibrationEvidence(
    report: Calibration.Report,
    bundle: RetentionData
) {
    Column(modifier = Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!report.hasPairs) {
            Text(
                stringResource(R.string.stats_calibration_excluded, report.excluded),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return@Column
        }
        report.grades.filter { it.pairs > 0 }.forEach { grade ->
            Text(
                stringResource(
                    R.string.stats_calibration_grade_row,
                    grade.grade.stored,
                    grade.pairs,
                    grade.cards,
                    formatPct(grade.recall ?: 0.0),
                    formatPct(grade.predictedMean ?: 0.0)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        ContrastLine(
            label = stringResource(R.string.stats_calibration_easy_vs_good),
            contrast = report.contrast1,
            insufficient = report.contrast1.low == null
        )
        ContrastLine(
            label = stringResource(R.string.stats_calibration_hard_vs_good),
            contrast = report.contrast2,
            insufficient = report.hardUnderpowered || report.contrast2.low == null
        )
        bundle.cutSuggestion?.let { suggestion ->
            // The actionable conclusion, never an action: the learner sets the
            // two fields, so the line names the pair and says so.
            Text(
                text = when (suggestion.status) {
                    Calibration.CutSuggestion.Status.NEEDS_EVIDENCE ->
                        stringResource(R.string.stats_cuts_needs_evidence)

                    Calibration.CutSuggestion.Status.KEEP ->
                        stringResource(
                            R.string.stats_cuts_keep,
                            suggestion.nextFast,
                            suggestion.nextSlow
                        )

                    Calibration.CutSuggestion.Status.AT_LIMIT ->
                        // The wall is the one the evidence pushed against:
                        // the Easy cut's floor, or the Hard cut above it.
                        stringResource(
                            if (report.contrast1.direction == Calibration.Direction.RAISE) {
                                R.string.stats_cuts_limit_hard
                            } else {
                                R.string.stats_cuts_limit
                            },
                            suggestion.nextFast,
                            suggestion.nextSlow
                        )

                    Calibration.CutSuggestion.Status.STEP_DOWN,
                    Calibration.CutSuggestion.Status.STEP_UP,
                    // Never produced by the contrast path, but the enum can
                    // express it: fall back to the same "try X / Y" line.
                    Calibration.CutSuggestion.Status.FROM_TIMES ->
                        stringResource(
                            R.string.stats_cuts_step,
                            suggestion.nextFast,
                            suggestion.nextSlow,
                            suggestion.currentFast,
                            suggestion.currentSlow
                        )
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (suggestion.changes) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        report.followUp.filter { it.grade != Calibration.GradeClass.HARD }.forEach { follow ->
            Text(
                stringResource(
                    R.string.stats_calibration_follow_up,
                    follow.grade.stored,
                    formatPct(follow.rate ?: 0.0),
                    follow.due
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        report.firstExposure.filter { it.count > 0 }.forEach { exposure ->
            Text(
                stringResource(
                    R.string.stats_calibration_first_exposure,
                    exposure.grade.stored,
                    exposure.count,
                    formatPct(exposure.recall ?: 0.0)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            stringResource(
                if (report.followUpGatePassed) R.string.stats_calibration_follow_up_met
                else R.string.stats_calibration_follow_up_not_met
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val precision = report.readiness.halfWidth?.let { "±" + formatPp(it) + " pp" } ?: "—"
        Text(
            stringResource(
                R.string.stats_calibration_readiness,
                report.readiness.pairs,
                report.readiness.bindingCards,
                precision,
                report.readiness.calendarDays
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * When the evidence window started, and whether a parameter refit makes it
 * unreliable. The date is formatted for the device locale and time zone, never shown as the
 * raw epoch millis the report stores. [evidenceWindowCaption] gates the whole
 * block so a learner with no reviews sees no caption at all.
 */
@Composable
private fun CalibrationEpochCaption(report: Calibration.Report) {
    val caption = evidenceWindowCaption(report)
    if (!caption.show) return
    val date = formatEvidenceDate(caption.epochStart)
    Column(
        modifier = Modifier.padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            stringResource(R.string.stats_calibration_window_began, date),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (caption.refit) {
            Text(
                stringResource(R.string.stats_calibration_window_refit),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ContrastLine(
    label: String,
    contrast: Calibration.Contrast,
    insufficient: Boolean
) {
    val decision = when {
        insufficient || contrast.low == null || contrast.high == null ->
            stringResource(R.string.stats_calibration_not_enough)
        contrast.direction == Calibration.Direction.LOWER ->
            stringResource(R.string.stats_calibration_lower)
        contrast.direction == Calibration.Direction.RAISE ->
            stringResource(R.string.stats_calibration_raise)
        else -> stringResource(R.string.stats_calibration_no_change)
    }
    Text(
        stringResource(
            R.string.stats_calibration_contrast_disclosed,
            label,
            formatBound(contrast.value),
            formatBound(contrast.low),
            formatBound(contrast.high),
            decision
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** A probability as a one-decimal percentage point value. */
private fun formatPp(value: Double): String =
    String.format(Locale.ENGLISH, "%.1f", value * 100)

/** Signed percentage points, for a contrast or an interval bound. */
private fun formatSignedPp(value: Double): String {
    val text = String.format(Locale.ENGLISH, "%.1f", value * 100)
    return if (value >= 0) "+$text" else text
}

/**
 * A contrast value or bound as a complete signed-percentage-point token. A
 * missing bound is genuinely unknown, so it reads as a bare dash — never a
 * fabricated "+0.0 pp" with a stray unit appended by the format string.
 */
internal fun formatBound(value: Double?): String =
    value?.let { formatSignedPp(it) + " pp" } ?: EM_DASH

private const val EM_DASH = "—"

/**
 * The pure decision behind the evidence-window caption. No Compose and no
 * formatting here, so it can be tested on the JVM: the caption is shown only
 * when the report actually carries evidence inside a dated window, and the
 * refit line is shown only when the report says a refit restarted that window.
 */
internal data class EvidenceWindowCaption(
    val show: Boolean,
    val epochStart: Long,
    val refit: Boolean
)

internal fun evidenceWindowCaption(report: Calibration.Report): EvidenceWindowCaption {
    val show = !report.isEmpty && report.epochStart > 0L && report.epochDays > 0
    return EvidenceWindowCaption(
        show = show,
        epochStart = report.epochStart,
        refit = show && report.readiness.refitInEpoch
    )
}

/** A device-locale, device-time-zone date for the evidence window's start. */
internal fun formatEvidenceDate(
    epochMs: Long,
    locale: Locale = Locale.getDefault()
): String = DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(epochMs))

private fun Double.roundTo3(): String = String.format(Locale.ENGLISH, "%.3f", this)

/**
 * Which axis a weakest-first slice is keyed by: a tag bar carries its value in
 * the label, while a category bar needs an id looked up from a card in the bar.
 */
private enum class SliceKind { TAG, CATEGORY }

/** The two follow-up buttons a bar offers when it has enough scope to name one. */
private data class BarActions(val study: () -> Unit, val retest: () -> Unit)

private fun paperBarActions(
    paperId: String,
    onStudy: (StatsActionScope) -> Unit,
    onRetest: (StatsActionScope) -> Unit
): BarActions {
    val scope = StatsActionScope.fromPaper(paperId)
    return BarActions(study = { onStudy(scope) }, retest = { onRetest(scope) })
}

private fun categoryBarActions(
    ref: CardReference,
    onStudyCategory: (CardReference) -> Unit,
    onRetestCategory: (CardReference) -> Unit
): BarActions = BarActions(
    study = { onStudyCategory(ref) },
    retest = { onRetestCategory(ref) }
)

@Composable
private fun GroupRetentionCard(
    bundle: RetentionData,
    scopePaperId: String?,
    onOpenCard: (CardReference) -> Unit,
    onStudy: (StatsActionScope) -> Unit,
    onRetest: (StatsActionScope) -> Unit,
    onStudyCategory: (CardReference) -> Unit,
    onRetestCategory: (CardReference) -> Unit
) {
    ChartCard(
        testTag = "stats-group-retention",
        title = {
            ChartTitle(
                if (bundle.groupIsPaper) R.string.stats_by_group else R.string.stats_by_category_all
            )
        },
        subtitle = { ChartSubtitle(R.string.stats_by_group_help) }
    ) {
        DrillHint()
        bundle.groupRetention.forEach { group ->
            val ref = group.drill
            // A paper-title bar can name its paper outright; a category bar
            // carries only titles, so its id is resolved from a card inside it.
            val actions = when {
                // A paper-title bar owns its paper even in the all-papers view.
                bundle.groupIsPaper -> (ref?.paperId ?: scopePaperId)?.let { pid ->
                    paperBarActions(pid, onStudy, onRetest)
                }
                // A category bar spans papers when no paper is selected; its
                // drill card's paper is first-writer-wins, so offering a
                // "this category" action there would study the wrong paper.
                scopePaperId != null && ref != null ->
                    categoryBarActions(ref, onStudyCategory, onRetestCategory)
                else -> null
            }
            RetentionBar(
                label = group.label,
                reviews = group.reviews,
                retention = group.retention,
                onClick = ref?.let { { onOpenCard(it) } },
                actions = actions
            )
        }
    }
}

@Composable
private fun IntervalCard(
    bundle: RetentionData,
    scopePaperId: String?,
    onOpenCard: (CardReference) -> Unit,
    onStudy: (StatsActionScope) -> Unit,
    onRetest: (StatsActionScope) -> Unit
) {
    ChartCard(
        testTag = "stats-interval-retention",
        title = { ChartTitle(R.string.stats_by_interval) },
        subtitle = { ChartSubtitle(R.string.stats_by_interval_help) }
    ) {
        DrillHint()
        bundle.intervalRetention.forEach { band ->
            val ref = band.drill
            // An interval band spans papers in the all-papers view, and its
            // drill card's paper is arbitrary. Only offer an action when the
            // learner has chosen a paper explicitly.
            val actions = scopePaperId?.let { paperBarActions(it, onStudy, onRetest) }
            RetentionBar(
                label = intervalLabel(band.band),
                reviews = band.reviews,
                retention = band.retention,
                onClick = ref?.let { { onOpenCard(it) } },
                actions = actions
            )
        }
    }
}

@Composable
private fun DrillHint() {
    Text(
        stringResource(R.string.stats_group_bar_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp)
    )
}

/** The plan's six bands, in their fixed order (plan §6.1). */
@Composable
private fun intervalLabel(band: IntervalBand): String = when (band) {
    IntervalBand.FIRST -> stringResource(R.string.stats_interval_first)
    IntervalBand.D1_7 -> stringResource(R.string.stats_interval_1_7)
    IntervalBand.D8_21 -> stringResource(R.string.stats_interval_8_21)
    IntervalBand.D22_60 -> stringResource(R.string.stats_interval_22_60)
    IntervalBand.D61_180 -> stringResource(R.string.stats_interval_61_180)
    IntervalBand.D181_PLUS -> stringResource(R.string.stats_interval_181_plus)
}

/** A weakest-first slice (tags or all-papers categories, plan §6.2/§6.3). */
@Composable
private fun SliceCard(
    rows: List<GroupRetention>,
    @StringRes titleRes: Int,
    @StringRes helpRes: Int,
    testTag: String,
    scopePaperId: String?,
    onOpenCard: (CardReference) -> Unit,
    kind: SliceKind,
    onStudy: (StatsActionScope) -> Unit,
    onRetest: (StatsActionScope) -> Unit,
    onStudyCategory: (CardReference) -> Unit,
    onRetestCategory: (CardReference) -> Unit
) {
    ChartCard(
        testTag = testTag,
        title = { ChartTitle(titleRes) },
        subtitle = { ChartSubtitle(helpRes) }
    ) {
        DrillHint()
        rows.forEach { row ->
            val ref = row.drill
            // Both slices span papers: their drill cards only name one paper
            // by first-writer-wins. Without an explicit paper scope there is
            // no honest destination for these actions, so leave the bars
            // read-only instead of studying a paper the learner did not pick.
            val actions = when {
                scopePaperId == null -> null
                kind == SliceKind.TAG -> {
                    val scope = StatsActionScope.fromTag(row, scopePaperId)
                    BarActions(
                        study = { onStudy(scope) },
                        retest = { onRetest(scope) }
                    )
                }
                ref != null -> categoryBarActions(ref, onStudyCategory, onRetestCategory)
                else -> null
            }
            RetentionBar(
                label = row.label,
                reviews = row.reviews,
                retention = row.retention,
                onClick = ref?.let { { onOpenCard(it) } },
                actions = actions
            )
        }
    }
}

@Composable
private fun WeekdayCard(bundle: RetentionData) {
    ChartCard(
        testTag = "stats-weekday",
        title = { ChartTitle(R.string.stats_by_weekday) }
    ) {
        val dayLabels = listOf(
            R.string.weekday_mon, R.string.weekday_tue, R.string.weekday_wed,
            R.string.weekday_thu, R.string.weekday_fri, R.string.weekday_sat, R.string.weekday_sun
        )
        bundle.weekdayRetention.forEach { day ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(dayLabels[day.weekday]),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Column(Modifier.weight(1f)) {
                    MeterBar(
                        fraction = day.retention ?: 0.0,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(0.dp))
                Text(
                    retentionValue(day.retention, day.reviews),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun RetentionBar(
    label: String,
    reviews: Int,
    retention: Double?,
    onClick: (() -> Unit)? = null,
    actions: BarActions? = null
) {
    val studySpoken = stringResource(R.string.stats_action_study_these_a11y, label)
    val retestSpoken = stringResource(R.string.stats_action_retest_these_a11y, label)
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp)
    ) {
        Row(Modifier.fillMaxWidth()) {
            Text(
                label,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Text(
                retentionValue(retention, reviews),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(4.dp))
        MeterBar(
            fraction = retention ?: 0.0,
            color = MaterialTheme.colorScheme.primary
        )
        if (actions != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(
                    onClick = actions.study,
                    modifier = Modifier
                        .testTag("stats-bar-study")
                        .semantics { contentDescription = studySpoken }
                ) {
                    Text(stringResource(R.string.stats_action_study_these))
                }
                TextButton(
                    onClick = actions.retest,
                    modifier = Modifier
                        .testTag("stats-bar-retest")
                        .semantics { contentDescription = retestSpoken }
                ) {
                    Text(stringResource(R.string.stats_action_retest))
                }
            }
        }
    }
}

/** "92% · 148" or an em dash with the review count. */
private fun retentionValue(retention: Double?, reviews: Int): String =
    (retention?.let { formatPct(it) } ?: "—") + " · " + reviews
