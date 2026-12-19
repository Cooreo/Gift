package com.cooreo.gift.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cooreo.gift.MainActivity
import com.cooreo.gift.R
import com.cooreo.gift.data.GiftDatabase
import com.cooreo.gift.data.GiftRepository
import com.cooreo.gift.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        val incoming = intent ?: return
        when (incoming.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repository = GiftRepository(GiftDatabase.getInstance(appContext))
                        val settings = SettingsStore(appContext).settings.first()
                        ReminderScheduler.schedule(appContext, repository.getPeriods(), repository.getLogs(), settings)
                    } finally {
                        pending.finish()
                    }
                }
            }
            ReminderScheduler.ACTION_REMINDER -> {
                val pending = goAsync()
                val kind = runCatching { ReminderKind.valueOf(incoming.getStringExtra(ReminderScheduler.EXTRA_KIND).orEmpty()) }
                    .getOrDefault(ReminderKind.PERIOD)
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        showReminder(appContext, kind)
                        if (kind in setOf(ReminderKind.PERIOD, ReminderKind.FERTILE, ReminderKind.OVULATION, ReminderKind.PMS)) {
                            val repository = GiftRepository(GiftDatabase.getInstance(appContext))
                            val settings = SettingsStore(appContext).settings.first()
                            ReminderScheduler.schedule(appContext, repository.getPeriods(), repository.getLogs(), settings)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "gift_reminders"

        fun createChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.reminder_generic),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply { description = context.getString(R.string.reminder_generic) }
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
            }
        }

        suspend fun showReminder(context: Context, kind: ReminderKind) {
            val settings = SettingsStore(context).settings.first()
            if (!settings.notificationsEnabled) return
            if (kind == ReminderKind.DAILY && !settings.dailyReminder) return
            if (kind == ReminderKind.PILL && !settings.pillReminder) return
            val title = context.getString(R.string.app_name)
            val body = if (settings.discreetMode) {
                context.getString(R.string.reminder_generic)
            } else {
                val resource = when (kind) {
                    ReminderKind.PERIOD -> R.string.reminder_period
                    ReminderKind.FERTILE -> R.string.reminder_fertile
                    ReminderKind.OVULATION -> R.string.reminder_ovulation
                    ReminderKind.PMS -> R.string.reminder_pms
                    ReminderKind.DAILY -> R.string.reminder_daily
                    ReminderKind.PILL -> R.string.reminder_pill
                }
                context.getString(resource)
            }
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                5100 + kind.ordinal,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_gift)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(5100 + kind.ordinal, notification)
            } catch (_: SecurityException) {
                // The user has not granted the Android notification permission.
            }
        }
    }
}

class ReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val kind = runCatching { ReminderKind.valueOf(inputData.getString(KEY_KIND).orEmpty()) }
            .getOrDefault(ReminderKind.DAILY)
        ReminderReceiver.showReminder(applicationContext, kind)
        return Result.success()
    }

    companion object {
        private const val KEY_KIND = "kind"
        fun data(kind: ReminderKind) = androidx.work.workDataOf(KEY_KIND to kind.name)
    }
}
