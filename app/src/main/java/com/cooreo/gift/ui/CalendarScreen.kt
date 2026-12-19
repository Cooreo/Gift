package com.cooreo.gift.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.drawscope.Fill
import com.cooreo.gift.R
import com.cooreo.gift.cycle.CyclePhase
import com.cooreo.gift.cycle.CyclePrediction
import com.cooreo.gift.data.DayLogEntity
import com.cooreo.gift.data.GiftUiState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarScreen(
    state: GiftUiState,
    prediction: CyclePrediction,
    firstDayOfWeek: String,
    onOpenLog: (LocalDate) -> Unit,
    onSetPeriodDay: (LocalDate, Boolean) -> Unit,
) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selectedDate by remember { mutableStateOf<LocalDate?>(null) }
    var dragDistance by remember { mutableFloatStateOf(0f) }
    val firstDay = if (firstDayOfWeek == "sunday") DayOfWeek.SUNDAY else DayOfWeek.MONDAY
    val firstOfMonth = month.atDay(1)
    val offset = (firstOfMonth.dayOfWeek.value - firstDay.value + 7) % 7
    val totalCells = ((offset + month.lengthOfMonth() + 6) / 7) * 7
    val dates = (0 until totalCells).map { cell ->
        firstOfMonth.minusDays(offset.toLong()).plusDays(cell.toLong())
    }
    val weekdays = (0..6).map { firstDay.plus(it.toLong()).getDisplayName(TextStyle.NARROW, Locale.getDefault()) }

    Column(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, delta -> dragDistance += delta },
                    onDragEnd = {
                        if (dragDistance > 70f) month = month.minusMonths(1)
                        if (dragDistance < -70f) month = month.plusMonths(1)
                        dragDistance = 0f
                    },
                )
            }
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Rounded.ChevronLeft, stringResource(R.string.back), tint = GiftColors.white) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.calendar_month, month.month.getDisplayName(TextStyle.FULL, Locale.getDefault()), month.year), color = GiftColors.white, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { month = YearMonth.now() }) { Text(stringResource(R.string.today), color = GiftColors.accentLavender) }
            }
            IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Rounded.ChevronRight, stringResource(R.string.next), tint = GiftColors.white) }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            weekdays.forEach { day -> Text(day, color = GiftColors.muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(39.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
        Spacer(Modifier.height(5.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(dates) { date ->
                val inMonth = date.month == month.month && date.year == month.year
                CalendarDay(
                    date = date,
                    inMonth = inMonth,
                    selected = selectedDate == date,
                    prediction = prediction,
                    periods = state.periods,
                    today = LocalDate.now(),
                    onClick = { selectedDate = date },
                    onLongClick = {
                        if (!date.isAfter(LocalDate.now())) {
                            val marked = state.periods.any { it.contains(date, LocalDate.now()) }
                            onSetPeriodDay(date, !marked)
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        LegendRow()
    }

    selectedDate?.let { date ->
        val log = state.logs.firstOrNull { it.date == date.toString() }
        val isPeriod = state.periods.any { it.contains(date, LocalDate.now()) }
        val phase = prediction.phaseFor(date)
        ModalBottomSheet(
            onDismissRequest = { selectedDate = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = GiftColors.sheet,
            contentColor = GiftColors.ink,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            DayDetailsSheet(
                date = date,
                log = log,
                phase = phase,
                isPeriod = isPeriod,
                canEdit = !date.isAfter(LocalDate.now()),
                units = state.settings.units,
                onTogglePeriod = { onSetPeriodDay(date, !isPeriod) },
                onEdit = { onOpenLog(date); selectedDate = null },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CalendarDay(
    date: LocalDate,
    inMonth: Boolean,
    selected: Boolean,
    prediction: CyclePrediction,
    periods: List<com.cooreo.gift.data.PeriodEntity>,
    today: LocalDate,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val actual = periods.any { it.contains(date, today) }
    val predicted = prediction.predictedCycles.any { cycle -> date >= cycle.startDate && date <= cycle.periodEndDate } && date >= today
    val phase = prediction.phaseFor(date)
    val showPhaseDot = phase in setOf(CyclePhase.FERTILE_WINDOW, CyclePhase.OVULATION, CyclePhase.PMS)
    Box(
        Modifier.size(40.dp).clip(CircleShape).combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(34.dp)) {
            when {
                actual -> drawCircle(GiftColors.menstrual, style = Fill)
                predicted -> drawCircle(GiftColors.menstrual.copy(alpha = 0.45f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
                showPhaseDot -> drawCircle(phaseColor(phase).copy(alpha = 0.28f), style = Fill)
            }
            if (selected || date == today) {
                drawCircle(if (selected) GiftColors.white.copy(alpha = 0.8f) else GiftColors.accentLavender.copy(alpha = 0.5f), style = Stroke(1.dp.toPx()))
            }
            if (showPhaseDot && !actual && !predicted) {
                drawCircle(phaseColor(phase), radius = 2.dp.toPx(), center = androidx.compose.ui.geometry.Offset(size.width / 2, size.height - 4.dp.toPx()))
            }
        }
        Text(
            text = date.dayOfMonth.toString(),
            color = when {
                actual -> GiftColors.ink
                inMonth -> GiftColors.white
                else -> GiftColors.muted.copy(alpha = 0.45f)
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (date == today || selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@Composable
private fun LegendRow() {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        LegendItem(stringResource(R.string.flow), GiftColors.menstrual, dashed = false)
        LegendItem(stringResource(R.string.predicted_period), GiftColors.menstrual, dashed = true)
        LegendItem(stringResource(R.string.event_fertile), GiftColors.fertile, dashed = false)
    }
}

@Composable
private fun LegendItem(label: String, color: Color, dashed: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(11.dp)) {
            if (dashed) drawCircle(color, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))))
            else drawCircle(color)
        }
        Spacer(Modifier.width(5.dp))
        Text(label, color = GiftColors.muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun DayDetailsSheet(
    date: LocalDate,
    log: DayLogEntity?,
    phase: CyclePhase,
    isPeriod: Boolean,
    canEdit: Boolean,
    units: String,
    onTogglePeriod: () -> Unit,
    onEdit: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 30.dp)) {
        Text(formatDate(date), color = GiftColors.ink, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(phaseLabel(phase), color = phaseColor(phase), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(14.dp))
        if (log == null) Text(stringResource(R.string.no_log), color = GiftColors.mutedDark)
        else {
            val details = listOfNotNull(
                log.flow?.let { stringResource(R.string.flow) to it },
                log.symptoms.takeIf(String::isNotBlank)?.let { stringResource(R.string.symptoms) to it.replace('\u001f', '·') },
                log.moods.takeIf(String::isNotBlank)?.let { stringResource(R.string.mood) to it.replace('\u001f', '·') },
                log.note?.takeIf(String::isNotBlank)?.let { stringResource(R.string.note) to it },
                log.bbt?.let {
                    val value = if (units == "imperial") it * 9 / 5 + 32 else it
                    val unit = if (units == "imperial") "°F" else "°C"
                    stringResource(R.string.bbt) to String.format(Locale.getDefault(), "%.1f %s", value, unit)
                },
                log.weight?.let {
                    val value = if (units == "imperial") it * 2.20462 else it
                    val unit = if (units == "imperial") "lb" else "kg"
                    stringResource(R.string.weight) to String.format(Locale.getDefault(), "%.1f %s", value, unit)
                },
            )
            details.forEach { (label, value) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, color = GiftColors.mutedDark)
                    Text(value, color = GiftColors.ink, fontWeight = FontWeight.Medium)
                }
            }
        }
        if (canEdit) {
            Spacer(Modifier.height(14.dp))
            TextButton(onClick = onTogglePeriod) {
                Text(stringResource(if (isPeriod) R.string.remove_period_day else R.string.period_day_toggle), color = GiftColors.ink)
            }
            TextButton(onClick = onEdit) { Text(stringResource(R.string.edit_day), color = GiftColors.ink, fontWeight = FontWeight.SemiBold) }
        }
    }
}

private fun com.cooreo.gift.data.PeriodEntity.contains(date: LocalDate, today: LocalDate): Boolean {
    val start = runCatching { LocalDate.parse(startDate) }.getOrNull() ?: return false
    val end = endDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        ?: if (start.isAfter(today)) start else today
    return date >= start && date <= end
}
