package com.cooreo.gift.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cooreo.gift.R
import com.cooreo.gift.cycle.CyclePhase
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = GiftColors.glass),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(Modifier.padding(20.dp), content = content)
    }
}

@Composable
fun LightCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = GiftColors.sheet),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(20.dp), content = content)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text = text, modifier = modifier.padding(bottom = 12.dp), color = GiftColors.white, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
fun PrimaryPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = GiftColors.white, contentColor = GiftColors.ink),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
    ) { Text(text, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun SecondaryPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = GiftColors.white),
    ) { Text(text, fontWeight = FontWeight.Medium) }
}

@Composable
fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text, fontSize = 13.sp) },
        modifier = modifier,
        shape = RoundedCornerShape(50),
    )
}

@Composable
fun SettingRow(title: String, subtitle: String? = null, trailing: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, color = GiftColors.white, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        trailing()
    }
}

@Composable
fun DateChoice(label: String, date: LocalDate, onDate: (LocalDate) -> Unit, maxDate: LocalDate = LocalDate.now()) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().background(GiftColors.glassStrong, RoundedCornerShape(18.dp)).clickable {
            DatePickerDialog(
                context,
                { _, year, month, day -> onDate(LocalDate.of(year, month + 1, day)) },
                date.year,
                date.monthValue - 1,
                date.dayOfMonth,
            ).apply {
                datePicker.maxDate = maxDate.plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() - 1L
                show()
            }
        }.padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = GiftColors.muted, style = MaterialTheme.typography.bodyMedium)
        Text(formatDate(date), color = GiftColors.white, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SmallLabel(text: String, color: Color = GiftColors.muted) {
    Text(text.uppercase(Locale.getDefault()), color = color, style = MaterialTheme.typography.labelSmall, letterSpacing = 0.8.sp)
}

@Composable
fun PhaseTitle(phase: CyclePhase, color: Color = GiftColors.white) {
    Text(phaseLabel(phase), color = color, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
fun phaseLabel(phase: CyclePhase): String = stringResource(
    when (phase) {
        CyclePhase.MENSTRUAL -> R.string.phase_menstrual
        CyclePhase.FOLLICULAR -> R.string.phase_follicular
        CyclePhase.FERTILE_WINDOW -> R.string.phase_fertile
        CyclePhase.OVULATION -> R.string.phase_ovulation
        CyclePhase.LUTEAL_EARLY -> R.string.phase_luteal_early
        CyclePhase.LUTEAL_LATE -> R.string.phase_luteal_late
        CyclePhase.PMS -> R.string.phase_pms
        CyclePhase.UNKNOWN -> R.string.phase_unknown
    },
)

@Composable
fun phaseDescription(phase: CyclePhase): String = stringResource(
    when (phase) {
        CyclePhase.MENSTRUAL -> R.string.phase_description_menstrual
        CyclePhase.FOLLICULAR -> R.string.phase_description_follicular
        CyclePhase.FERTILE_WINDOW -> R.string.phase_description_fertile
        CyclePhase.OVULATION -> R.string.phase_description_ovulation
        CyclePhase.LUTEAL_EARLY, CyclePhase.LUTEAL_LATE, CyclePhase.PMS -> R.string.phase_description_luteal
        CyclePhase.UNKNOWN -> R.string.no_cycle_data
    },
)

fun phaseColor(phase: CyclePhase): Color = when (phase) {
    CyclePhase.MENSTRUAL -> GiftColors.menstrual
    CyclePhase.FOLLICULAR -> GiftColors.follicular
    CyclePhase.FERTILE_WINDOW -> GiftColors.fertile
    CyclePhase.OVULATION -> GiftColors.ovulation
    CyclePhase.LUTEAL_EARLY, CyclePhase.LUTEAL_LATE -> GiftColors.luteal
    CyclePhase.PMS -> GiftColors.pms
    CyclePhase.UNKNOWN -> GiftColors.mutedDark
}

fun formatDate(date: LocalDate): String = date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()))

@Composable
fun PhaseColorDot(phase: CyclePhase, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = CircleShape, color = phaseColor(phase), content = {})
}
