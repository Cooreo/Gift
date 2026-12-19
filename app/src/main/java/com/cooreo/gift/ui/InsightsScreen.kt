package com.cooreo.gift.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cooreo.gift.R
import com.cooreo.gift.cycle.CyclePhase
import com.cooreo.gift.cycle.CyclePrediction
import com.cooreo.gift.cycle.PredictionConfidence
import com.cooreo.gift.data.GiftUiState
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun InsightsScreen(state: GiftUiState, prediction: CyclePrediction) {
    val cycleLengths = prediction.samples.filterNot { it.isOutlier }.takeLast(8).map { it.days }
    val periodLengths = state.periods.mapNotNull { period ->
        val start = runCatching { LocalDate.parse(period.startDate) }.getOrNull() ?: return@mapNotNull null
        val end = period.endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@mapNotNull null
        ChronoUnit.DAYS.between(start, end).toInt() + 1
    }.takeLast(8)
    val groups = remember(state.logs, prediction) {
        state.logs.mapNotNull { log ->
            val date = runCatching { LocalDate.parse(log.date) }.getOrNull() ?: return@mapNotNull null
            val phase = prediction.phaseFor(date)
            if (phase == CyclePhase.UNKNOWN) null else phase to log
        }.groupBy({ it.first }, { it.second })
    }
    val regularity = prediction.standardDeviation?.let { (100.0 - it * 12.0).roundToInt().coerceIn(0, 100) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.cycle_at_glance))
                if (!prediction.hasData) {
                    Text(stringResource(R.string.no_stats), color = GiftColors.muted)
                } else {
                    Text(
                        stringResource(R.string.home_day, prediction.currentCycleDay ?: 1) + " · " + phaseLabel(prediction.currentPhase),
                        color = GiftColors.white,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.average_cycle) + ": ${prediction.averageCycleLength?.roundToInt() ?: prediction.cycleLength} ${stringResource(R.string.days)}",
                        color = GiftColors.muted,
                    )
                    Text(
                        stringResource(R.string.period_length) + ": ${prediction.periodLength} ${stringResource(R.string.days)}",
                        color = GiftColors.muted,
                    )
                    Text(
                        stringResource(R.string.confidence_line, confidenceText(prediction.confidence)),
                        color = GiftColors.muted,
                    )
                }
            }
        }
        if (!prediction.hasData || cycleLengths.isEmpty()) {
            item { GlassCard { Text(stringResource(R.string.no_stats), color = GiftColors.muted) } }
        } else {
            item {
                GlassCard {
                    SectionTitle(stringResource(R.string.stats_cycle_history))
                    HistoryChart(values = cycleLengths, color = GiftColors.fertile)
                    ValueLabels(cycleLengths)
                    Spacer(Modifier.height(15.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Metric(stringResource(R.string.average_cycle), "${prediction.averageCycleLength?.roundToInt() ?: prediction.cycleLength} ${stringResource(R.string.days)}")
                        Metric(stringResource(R.string.cycle_variability), prediction.standardDeviation?.let { "±${it.roundToInt()} ${stringResource(R.string.days)}" } ?: "—")
                    }
                }
            }
            item {
                GlassCard {
                    SectionTitle(stringResource(R.string.stats_period_history))
                    if (periodLengths.isEmpty()) Text("${prediction.periodLength} ${stringResource(R.string.days)}", color = GiftColors.white)
                    else {
                        HistoryChart(values = periodLengths, color = GiftColors.menstrual)
                        ValueLabels(periodLengths)
                    }
                }
            }
            if (regularity != null) {
                item {
                    GlassCard {
                        SectionTitle(stringResource(R.string.regularity_score))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text("$regularity", color = GiftColors.white, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                            Text(" / 100", color = GiftColors.muted, modifier = Modifier.padding(bottom = 5.dp))
                        }
                        Text(stringResource(R.string.regularity_explainer), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (groups.isNotEmpty()) {
                item { Text(stringResource(R.string.symptoms_by_phase), color = GiftColors.white, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
                items(groups.entries.sortedBy { phaseOrder(it.key) }) { (phase, logs) ->
                    PatternCard(phase, logs, moods = false)
                }
                item { Text(stringResource(R.string.mood_by_phase), color = GiftColors.white, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
                items(groups.entries.sortedBy { phaseOrder(it.key) }) { (phase, logs) ->
                    PatternCard(phase, logs, moods = true)
                }
            }
            if (prediction.irregularityWarning) {
                item { Text(stringResource(R.string.prediction_irregular), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall) }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun HistoryChart(values: List<Int>, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(132.dp)) {
        if (values.isEmpty()) return@Canvas
        val maxValue = max(1, values.maxOrNull() ?: 1).toFloat()
        val chartHeight = size.height - 12.dp.toPx()
        val barGap = 7.dp.toPx()
        val barWidth = ((size.width - barGap * (values.size + 1)) / values.size).coerceAtLeast(5.dp.toPx())
        val baseline = chartHeight
        drawLine(GiftColors.white.copy(alpha = 0.16f), androidx.compose.ui.geometry.Offset(0f, baseline), androidx.compose.ui.geometry.Offset(size.width, baseline), 1.dp.toPx())
        values.forEachIndexed { index, value ->
            val height = chartHeight * value / maxValue
            val left = barGap + index * (barWidth + barGap)
            drawRoundRect(
                color = color.copy(alpha = 0.45f + 0.5f * (index + 1) / values.size),
                topLeft = androidx.compose.ui.geometry.Offset(left, baseline - height),
                size = androidx.compose.ui.geometry.Size(barWidth, height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(7.dp.toPx(), 7.dp.toPx()),
            )
        }
    }
}

@Composable
private fun ValueLabels(values: List<Int>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        values.forEach { value -> Text(value.toString(), color = GiftColors.muted, style = MaterialTheme.typography.labelSmall) }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column {
        Text(label, color = GiftColors.muted, style = MaterialTheme.typography.labelSmall)
        Text(value, color = GiftColors.white, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun PatternCard(phase: CyclePhase, logs: List<com.cooreo.gift.data.DayLogEntity>, moods: Boolean) {
    val counts = logs.flatMap { log ->
        (if (moods) log.moods else log.symptoms).split('\u001f').filter(String::isNotBlank)
    }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3)
    if (counts.isEmpty()) return
    val context = LocalContext.current
    GlassCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            PhaseColorDot(phase, Modifier.size(10.dp))
            Spacer(Modifier.width(9.dp))
            Text(phaseLabel(phase), color = GiftColors.white, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(6.dp))
        Text(counts.joinToString(" · ") { "${symptomLabel(it.key, context)} (${it.value})" }, color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun confidenceText(confidence: PredictionConfidence): String = stringResource(
    when (confidence) {
        PredictionConfidence.LOW -> R.string.confidence_low
        PredictionConfidence.MEDIUM -> R.string.confidence_medium
        PredictionConfidence.HIGH -> R.string.confidence_high
    },
)

private fun symptomLabel(value: String, context: Context): String {
    val resource = when (value.lowercase()) {
        "cramps" -> R.string.symptom_cramps
        "headache" -> R.string.symptom_headache
        "bloating" -> R.string.symptom_bloating
        "back_pain", "backpain" -> R.string.symptom_back_pain
        "breast_tenderness", "breasttenderness", "tenderbreasts" -> R.string.symptom_breast_tenderness
        "acne" -> R.string.symptom_acne
        "nausea" -> R.string.symptom_nausea
        "fatigue" -> R.string.symptom_fatigue
        "insomnia" -> R.string.symptom_insomnia
        "cravings" -> R.string.symptom_cravings
        "constipation" -> R.string.symptom_constipation
        "diarrhea" -> R.string.symptom_diarrhea
        "migraine" -> R.string.symptom_migraine
        "dizziness" -> R.string.symptom_dizziness
        "happy" -> R.string.mood_happy
        "calm" -> R.string.mood_calm
        "sad" -> R.string.mood_sad
        "anxious" -> R.string.mood_anxious
        "irritable" -> R.string.mood_irritable
        "energetic" -> R.string.mood_energetic
        "sensitive" -> R.string.mood_sensitive
        "low" -> R.string.mood_low
        else -> return value.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
    return context.getString(resource)
}

@Composable
private fun stringResourceConfidence(confidence: PredictionConfidence): String = confidenceText(confidence)

@Composable
private fun regularityLabel(score: Int): String = stringResource(R.string.regularity_percentage, score)

private fun phaseOrder(phase: CyclePhase): Int = when (phase) {
    CyclePhase.MENSTRUAL -> 0
    CyclePhase.FOLLICULAR -> 1
    CyclePhase.FERTILE_WINDOW -> 2
    CyclePhase.OVULATION -> 3
    CyclePhase.LUTEAL_EARLY -> 4
    CyclePhase.LUTEAL_LATE -> 5
    CyclePhase.PMS -> 6
    CyclePhase.UNKNOWN -> 7
}
