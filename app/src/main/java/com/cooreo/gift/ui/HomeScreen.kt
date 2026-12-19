package com.cooreo.gift.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cooreo.gift.R
import com.cooreo.gift.cycle.CyclePhase
import com.cooreo.gift.cycle.CyclePrediction
import com.cooreo.gift.data.GiftUiState
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun HomeScreen(
    state: GiftUiState,
    prediction: CyclePrediction,
    onPeriodStarted: () -> Unit,
    onPeriodEnded: () -> Unit,
    onLogToday: () -> Unit,
    onOpenCalendar: () -> Unit,
) {
    val today = LocalDate.now()
    val day = prediction.currentCycleDay ?: 1
    val currentPhase = prediction.currentPhase
    val periodCountdown = when {
        !prediction.hasData -> stringResource(R.string.no_cycle_data)
        prediction.daysUntilNextPeriod == 0L -> stringResource(R.string.period_expected_today)
        prediction.daysUntilNextPeriod != null && prediction.daysUntilNextPeriod!! > 0 -> stringResource(R.string.period_in, prediction.daysUntilNextPeriod!!.toInt())
        else -> stringResource(R.string.period_late, day, prediction.daysLate.toInt())
    }
    val nextFertile = prediction.predictedCycles.firstOrNull { it.fertileEnd >= today }
    val currentFertileIsRelevant = prediction.currentFertileStart != null &&
        prediction.currentFertileEnd != null && !prediction.currentFertileEnd.isBefore(today)
    val fertileStart = if (currentFertileIsRelevant) prediction.currentFertileStart else nextFertile?.fertileStart
    val fertileEnd = if (currentFertileIsRelevant) prediction.currentFertileEnd else nextFertile?.fertileEnd
    val fertileCountdown = when {
        !prediction.hasData || fertileStart == null || fertileEnd == null -> null
        today in fertileStart..fertileEnd -> stringResource(R.string.fertile_today)
        fertileStart.isAfter(today) -> stringResource(R.string.fertile_in, java.time.temporal.ChronoUnit.DAYS.between(today, fertileStart).toInt())
        else -> null
    }
    val insight = phaseInsight(currentPhase)
    val events = remember(prediction, today, state.settings.goalMode) {
        val fertileEventLabel = when (state.settings.goalMode) {
            "conceive" -> R.string.event_fertile_conceive
            "awareness" -> R.string.event_fertile_awareness
            else -> R.string.event_fertile
        }
        val currentEvents = listOfNotNull(
            prediction.nextPeriodDate?.let { HomeEvent(it, R.string.event_period, CyclePhase.MENSTRUAL) },
            prediction.currentFertileStart?.let { HomeEvent(it, fertileEventLabel, CyclePhase.FERTILE_WINDOW) },
            prediction.currentOvulationDate?.let { HomeEvent(it, R.string.event_ovulation, CyclePhase.OVULATION) },
            prediction.currentPmsStart?.let { HomeEvent(it, R.string.event_pms, CyclePhase.PMS) },
        )
        val futureEvents = prediction.predictedCycles.flatMap { cycle ->
            listOf(
                HomeEvent(cycle.startDate, R.string.event_period, CyclePhase.MENSTRUAL),
                HomeEvent(cycle.fertileStart, fertileEventLabel, CyclePhase.FERTILE_WINDOW),
                HomeEvent(cycle.ovulationDate, R.string.event_ovulation, CyclePhase.OVULATION),
                HomeEvent(cycle.pmsStart, R.string.event_pms, CyclePhase.PMS),
            )
        }
        (currentEvents + futureEvents).filter { !it.date.isBefore(today) }
            .distinctBy { it.date to it.label }
            .sortedBy { it.date }
            .take(3)
    }
    val isBleedingToday = state.periods.any { period ->
        val start = runCatching { LocalDate.parse(period.startDate) }.getOrNull() ?: return@any false
        val end = period.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: today
        today in start..end
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(4.dp))
                CycleRing(prediction = prediction, today = today, day = day)
                Spacer(Modifier.height(2.dp))
                GlassCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(periodCountdown, color = GiftColors.white, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (prediction.hasData && prediction.dateToleranceDays > 0 && prediction.nextPeriodDate != null) {
                                val expected = prediction.nextPeriodDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()))
                                Text(stringResource(R.string.expected_range, expected, prediction.dateToleranceDays), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text(confidenceLabel(prediction), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (prediction.hasData) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(stringResource(R.string.average_cycle), color = GiftColors.muted, style = MaterialTheme.typography.labelSmall)
                                Text("${prediction.cycleLength} ${stringResource(R.string.days)}", color = GiftColors.white, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (prediction.daysLate > 0 && !isBleedingToday) {
                        TextButton(onClick = onPeriodStarted, modifier = Modifier.padding(top = 3.dp)) {
                            Text(stringResource(R.string.it_started_today), color = GiftColors.accentLavender)
                        }
                    }
                }
            }
        }
        if (fertileCountdown != null) {
            item {
                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PhaseColorDot(CyclePhase.FERTILE_WINDOW, Modifier.size(10.dp))
                        Spacer(Modifier.size(10.dp))
                        Column {
                            Text(fertileCountdown, color = GiftColors.white, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.estimated_not_guarantee), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        item {
            GlassCard {
                Text(
                    stringResource(when (state.settings.goalMode) {
                        "conceive" -> R.string.today_insight_conceive
                        "awareness" -> R.string.today_insight_awareness
                        else -> R.string.today_insight
                    }),
                    color = GiftColors.accentLavender,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(8.dp))
                Text(phaseDescription(currentPhase), color = GiftColors.white, style = MaterialTheme.typography.bodyMedium)
                if (prediction.hasData) {
                    Spacer(Modifier.height(14.dp))
                    InsightRows(insight)
                    Spacer(Modifier.height(14.dp))
                    Text(stringResource(R.string.phase_note_tips), color = GiftColors.accentLavender, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(phaseTip(currentPhase)), color = GiftColors.white, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryPill(
                    text = stringResource(if (isBleedingToday) R.string.period_ended else R.string.period_started),
                    modifier = Modifier.weight(1f),
                    onClick = if (isBleedingToday) onPeriodEnded else onPeriodStarted,
                )
                PrimaryPill(stringResource(R.string.log_today), modifier = Modifier.weight(1f), onClick = onLogToday)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.upcoming), color = GiftColors.white, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onOpenCalendar) { Text(stringResource(R.string.tab_calendar), color = GiftColors.accentLavender) }
            }
        }
        if (events.isEmpty()) {
            item { GlassCard { Text(stringResource(R.string.no_cycle_data), color = GiftColors.muted) } }
        } else {
            items(events) { event ->
                GlassCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        PhaseColorDot(event.phase, Modifier.size(12.dp))
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(event.label), color = GiftColors.white, fontWeight = FontWeight.Medium)
                            Text(event.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        if (prediction.irregularityWarning) {
            item {
                Text(stringResource(R.string.prediction_irregular), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 3.dp))
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun CycleRing(prediction: CyclePrediction, today: LocalDate, day: Int) {
    val animate = animationsEnabled()
    val drawProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = if (animate) tween(1_000) else tween(0),
        label = "cycle-ring-draw",
    )
    val transition = rememberInfiniteTransition(label = "cycle-dot-pulse")
    val pulse = if (animate && prediction.hasData) {
        transition.animateFloat(0.85f, 1.1f, infiniteRepeatable(tween(1_200), RepeatMode.Reverse), label = "cycle-dot-scale").value
    } else 1f
    val dotCount = prediction.cycleLength.coerceIn(18, 45)
    val displayDay = day.coerceIn(1, dotCount)
    Box(Modifier.size(286.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(286.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val ringRadius = size.minDimension * 0.395f
            drawCircle(Color.White.copy(alpha = 0.13f), radius = ringRadius, center = center, style = Stroke(width = 1.1.dp.toPx()))
            val spacing = (2.0 * PI / dotCount).toFloat()
            repeat(dotCount) { index ->
                val angle = -PI.toFloat() / 2f + index * spacing
                val position = Offset(center.x + cos(angle) * ringRadius, center.y + sin(angle) * ringRadius)
                val cycleDate = today.plusDays((index - displayDay + 1).toLong())
                val phase = prediction.phaseFor(cycleDate)
                val isCurrent = prediction.hasData && index == displayDay - 1
                val baseColor = if (prediction.hasData) phaseColor(phase) else GiftColors.mutedDark
                val radius = when {
                    isCurrent -> 6.1.dp.toPx() * pulse
                    index % 5 == 0 -> 3.8.dp.toPx()
                    else -> 3.1.dp.toPx()
                }
                if (isCurrent) drawCircle(baseColor.copy(alpha = 0.23f), radius = radius * 2.15f, center = position)
                drawCircle(baseColor.copy(alpha = (0.35f + drawProgress * 0.65f)), radius = radius, center = position)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (prediction.hasData) stringResource(R.string.home_day, day) else stringResource(R.string.no_cycle_data),
                color = GiftColors.white,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(3.dp))
            PhaseTitle(prediction.currentPhase, color = phaseColor(prediction.currentPhase))
            if (prediction.hasData) {
                Text(confidenceLabel(prediction), color = GiftColors.muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun confidenceLabel(prediction: CyclePrediction): String = stringResource(
    when (prediction.confidence) {
        com.cooreo.gift.cycle.PredictionConfidence.LOW -> R.string.confidence_low
        com.cooreo.gift.cycle.PredictionConfidence.MEDIUM -> R.string.confidence_medium
        com.cooreo.gift.cycle.PredictionConfidence.HIGH -> R.string.confidence_high
    },
)

@Composable
private fun InsightRows(insight: List<InsightNote>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        insight.forEach { note ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Text(stringResource(note.label), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.size(12.dp))
                Text(stringResource(note.value), color = GiftColors.white, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
        }
    }
}

private data class HomeEvent(val date: LocalDate, val label: Int, val phase: CyclePhase)
private data class InsightNote(val label: Int, val value: Int)

private fun phaseTip(phase: CyclePhase): Int = when (phase) {
    CyclePhase.MENSTRUAL -> R.string.tip_menstrual
    CyclePhase.FOLLICULAR -> R.string.tip_follicular
    CyclePhase.FERTILE_WINDOW, CyclePhase.OVULATION -> R.string.tip_fertile
    CyclePhase.LUTEAL_EARLY, CyclePhase.LUTEAL_LATE, CyclePhase.PMS -> R.string.tip_luteal
    CyclePhase.UNKNOWN -> R.string.tip_follicular
}

private fun phaseInsight(phase: CyclePhase): List<InsightNote> {
    val values = when (phase) {
        CyclePhase.MENSTRUAL -> listOf(R.string.energy_low, R.string.mood_quiet, R.string.skin_sensitive, R.string.appetite_comfort)
        CyclePhase.FOLLICULAR -> listOf(R.string.energy_rising, R.string.mood_fresh, R.string.skin_clearer, R.string.appetite_balanced)
        CyclePhase.FERTILE_WINDOW, CyclePhase.OVULATION -> listOf(R.string.energy_bright, R.string.mood_social, R.string.skin_glow, R.string.appetite_steady)
        CyclePhase.LUTEAL_EARLY -> listOf(R.string.energy_steady, R.string.mood_steady, R.string.skin_change, R.string.appetite_steady)
        CyclePhase.LUTEAL_LATE, CyclePhase.PMS -> listOf(R.string.energy_slower, R.string.mood_tender, R.string.skin_change, R.string.appetite_cravings)
        CyclePhase.UNKNOWN -> emptyList()
    }
    return listOf(R.string.phase_note_energy, R.string.phase_note_mood, R.string.phase_note_skin, R.string.phase_note_appetite)
        .zip(values).map { (label, value) -> InsightNote(label, value) }
}
