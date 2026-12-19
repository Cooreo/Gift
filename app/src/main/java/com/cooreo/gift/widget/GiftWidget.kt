package com.cooreo.gift.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.action.clickable
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.glance.unit.dp
import androidx.glance.unit.sp
import androidx.glance.action.actionStartActivity
import androidx.glance.layout.defaultWeight
import androidx.glance.layout.fillMaxWidth
import com.cooreo.gift.MainActivity
import com.cooreo.gift.R
import com.cooreo.gift.cycle.CycleDayLog
import com.cooreo.gift.cycle.CyclePeriod
import com.cooreo.gift.cycle.CyclePhase
import com.cooreo.gift.cycle.PredictionEngine
import com.cooreo.gift.data.GiftDatabase
import com.cooreo.gift.data.SettingsStore
import com.cooreo.gift.ui.GiftColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate

class GiftWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GiftGlanceWidget
}

object GiftGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val model = withContext(Dispatchers.IO) {
            val database = GiftDatabase.getInstance(context)
            val periods = database.giftDao().getPeriods()
            val logs = database.giftDao().getLogs()
            val settings = SettingsStore(context).settings.first()
            val today = LocalDate.now()
            val prediction = PredictionEngine.predict(
                periods = periods.mapNotNull { period -> runCatching {
                    CyclePeriod(LocalDate.parse(period.startDate), period.endDate?.let(LocalDate::parse))
                }.getOrNull() },
                logs = logs.mapNotNull { log -> runCatching {
                    CycleDayLog(LocalDate.parse(log.date), log.ovulationTest, log.bbt)
                }.getOrNull() },
                today = today,
                lutealDays = settings.lutealDays,
                cycleLengthOverride = settings.cycleLengthOverride,
                periodLengthOverride = settings.periodLengthOverride,
            )
            val phaseResource = when (prediction.currentPhase) {
                CyclePhase.MENSTRUAL -> R.string.phase_menstrual
                CyclePhase.FOLLICULAR -> R.string.phase_follicular
                CyclePhase.FERTILE_WINDOW -> R.string.phase_fertile
                CyclePhase.OVULATION -> R.string.phase_ovulation
                CyclePhase.LUTEAL_EARLY -> R.string.phase_luteal_early
                CyclePhase.LUTEAL_LATE -> R.string.phase_luteal_late
                CyclePhase.PMS -> R.string.phase_pms
                CyclePhase.UNKNOWN -> R.string.phase_unknown
            }
            if (settings.lockEnabled && settings.pinHash.isNotBlank()) {
                WidgetModel(locked = true, lockedMessage = context.getString(R.string.widget_locked))
            } else {
                val cycleDay = prediction.currentCycleDay ?: 1
                val countdown = prediction.daysUntilNextPeriod
                val until = when {
                    !prediction.hasData -> context.getString(R.string.no_cycle_data)
                    countdown == 0L -> context.getString(R.string.period_expected_today)
                    countdown != null && countdown > 0 -> context.getString(R.string.period_in, countdown.toInt())
                    countdown != null -> context.getString(R.string.period_late, cycleDay, prediction.daysLate.toInt())
                    else -> context.getString(R.string.no_cycle_data)
                }
                WidgetModel(context.getString(R.string.home_day, cycleDay), context.getString(phaseResource), until)
            }
        }
        provideContent { WidgetContent(model) }
    }
}

private data class WidgetModel(
    val day: String = "",
    val phase: String = "",
    val countdown: String = "",
    val locked: Boolean = false,
    val lockedMessage: String = "",
)

@Composable
private fun WidgetContent(model: WidgetModel) {
    Column(
        modifier = GlanceModifier.fillMaxSize()
            .background(ColorProvider(GiftColors.nightMid))
            .padding(16.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        if (model.locked) {
            Text(model.lockedMessage, style = TextStyle(color = ColorProvider(GiftColors.muted), fontSize = 13.sp))
        } else {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Text(model.day, style = TextStyle(color = ColorProvider(GiftColors.accentLavender), fontSize = 18.sp, fontWeight = FontWeight.Bold))
                Spacer(GlanceModifier.defaultWeight())
                Text(model.phase, style = TextStyle(color = ColorProvider(GiftColors.white), fontSize = 13.sp))
            }
            Spacer(GlanceModifier.height(8.dp))
            Text(model.countdown, style = TextStyle(color = ColorProvider(GiftColors.muted), fontSize = 12.sp))
        }
    }
}
