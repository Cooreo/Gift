package com.cooreo.gift.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.cooreo.gift.cycle.CycleDayLog
import com.cooreo.gift.cycle.CyclePeriod
import com.cooreo.gift.cycle.PredictionEngine
import com.cooreo.gift.data.AppSettings
import com.cooreo.gift.data.DayLogEntity
import com.cooreo.gift.data.PeriodEntity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

object ReminderScheduler {
    private val oneShotIds = listOf(4101, 4102, 4103, 4104)

    fun schedule(context: Context, periods: List<PeriodEntity>, logs: List<DayLogEntity>, settings: AppSettings) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        oneShotIds.forEach { id -> alarmManager.cancel(alarmIntent(appContext, id, "")) }
        if (!settings.notificationsEnabled) {
            WorkManager.getInstance(appContext).cancelUniqueWork("gift-daily-reminder")
            WorkManager.getInstance(appContext).cancelUniqueWork("gift-pill-reminder")
            return
        }
        val today = LocalDate.now()
        val prediction = PredictionEngine.predict(
            periods = periods.mapNotNull { period ->
                runCatching { CyclePeriod(LocalDate.parse(period.startDate), period.endDate?.let(LocalDate::parse)) }.getOrNull()
            },
            logs = logs.mapNotNull { log ->
                runCatching { CycleDayLog(LocalDate.parse(log.date), log.ovulationTest, log.bbt) }.getOrNull()
            },
            today = today,
            lutealDays = settings.lutealDays,
            cycleLengthOverride = settings.cycleLengthOverride,
            periodLengthOverride = settings.periodLengthOverride,
        )
        if (prediction.hasData) {
            val cycles = prediction.predictedCycles
            val candidates = listOf(
                Triple(4101, ReminderKind.PERIOD, (listOfNotNull(prediction.nextPeriodDate) + cycles.map { it.startDate }).distinct().map { it.minusDays(settings.notificationLeadDays.toLong()) }),
                Triple(4102, ReminderKind.FERTILE, listOfNotNull(prediction.currentFertileStart) + cycles.map { it.fertileStart }),
                Triple(4103, ReminderKind.OVULATION, listOfNotNull(prediction.currentOvulationDate) + cycles.map { it.ovulationDate }),
                Triple(4104, ReminderKind.PMS, listOfNotNull(prediction.currentPmsStart) + cycles.map { it.pmsStart }),
            )
            val nowMillis = System.currentTimeMillis()
            candidates.forEach { (id, kind, dates) ->
                val target = dates.distinct().sorted().asSequence()
                    .filter { !it.isBefore(today) }
                    .map { it.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
                    .firstOrNull { it > nowMillis }
                if (target != null) scheduleAlarm(appContext, id, kind, target)
            }
        }
        scheduleDailyWork(appContext, "gift-daily-reminder", ReminderKind.DAILY, settings.dailyReminder, parseTime(settings.dailyReminderTime, LocalTime.of(20, 30)))
        scheduleDailyWork(appContext, "gift-pill-reminder", ReminderKind.PILL, settings.pillReminder, parseTime(settings.pillReminderTime, LocalTime.of(9, 0)))
    }

    private fun parseTime(value: String, fallback: LocalTime): LocalTime = runCatching { LocalTime.parse(value) }.getOrDefault(fallback)

    private fun scheduleDailyWork(context: Context, uniqueName: String, kind: ReminderKind, enabled: Boolean, time: LocalTime) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(uniqueName)
        if (!enabled) return
        val now = LocalDateTime.now()
        var next = now.toLocalDate().atTime(time)
        if (!next.isAfter(now)) next = next.plusDays(1)
        val delay = java.time.Duration.between(now, next).toMillis().coerceAtLeast(1_000)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(ReminderWorker.data(kind))
            .build()
        workManager.enqueueUniquePeriodicWork(uniqueName, ExistingPeriodicWorkPolicy.REPLACE, request)
    }

    private fun scheduleAlarm(context: Context, id: Int, kind: ReminderKind, triggerAt: Long) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = alarmIntent(context, id, kind.name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.canScheduleExactAlarms()) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
        }
    }

    private fun alarmIntent(context: Context, id: Int, kind: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ACTION_REMINDER
            putExtra(EXTRA_KIND, kind)
        }
        return PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    const val ACTION_REMINDER = "com.cooreo.gift.ACTION_REMINDER"
    const val EXTRA_KIND = "reminder_kind"
}

enum class ReminderKind { PERIOD, FERTILE, OVULATION, PMS, DAILY, PILL }
