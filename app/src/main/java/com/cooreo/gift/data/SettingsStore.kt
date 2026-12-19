package com.cooreo.gift.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import java.util.Locale

private val Context.giftDataStore by preferencesDataStore(name = "gift_settings")

data class AppSettings(
    val onboardingComplete: Boolean = false,
    val cycleLengthOverride: Int = 0,
    val periodLengthOverride: Int = 0,
    val lutealDays: Int = 14,
    val notificationsEnabled: Boolean = false,
    val notificationLeadDays: Int = 2,
    val discreetMode: Boolean = true,
    val dailyReminder: Boolean = false,
    val dailyReminderTime: String = "20:30",
    val pillReminder: Boolean = false,
    val pillReminderTime: String = "09:00",
    val goalMode: String = "tracking",
    val firstDayOfWeek: String = "monday",
    val units: String = "metric",
    val accent: String = "lavender",
    val lockEnabled: Boolean = false,
    val pinHash: String = "",
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val onboarding = booleanPreferencesKey("onboarding_complete")
        val cycleLength = intPreferencesKey("cycle_length_override")
        val periodLength = intPreferencesKey("period_length_override")
        val luteal = intPreferencesKey("luteal_days")
        val notifications = booleanPreferencesKey("notifications_enabled")
        val leadDays = intPreferencesKey("notification_lead_days")
        val discreet = booleanPreferencesKey("discreet_mode")
        val dailyReminder = booleanPreferencesKey("daily_reminder")
        val dailyReminderTime = stringPreferencesKey("daily_reminder_time")
        val pillReminder = booleanPreferencesKey("pill_reminder")
        val pillReminderTime = stringPreferencesKey("pill_reminder_time")
        val goal = stringPreferencesKey("goal_mode")
        val firstDay = stringPreferencesKey("first_day_of_week")
        val units = stringPreferencesKey("units")
        val accent = stringPreferencesKey("accent")
        val lock = booleanPreferencesKey("lock_enabled")
        val pinHash = stringPreferencesKey("pin_hash")
    }

    val settings: Flow<AppSettings> = context.giftDataStore.data.map { values ->
        AppSettings(
            onboardingComplete = values[Keys.onboarding] ?: false,
            cycleLengthOverride = values[Keys.cycleLength] ?: 0,
            periodLengthOverride = values[Keys.periodLength] ?: 0,
            lutealDays = values[Keys.luteal] ?: 14,
            notificationsEnabled = values[Keys.notifications] ?: false,
            notificationLeadDays = values[Keys.leadDays] ?: 2,
            discreetMode = values[Keys.discreet] ?: true,
            dailyReminder = values[Keys.dailyReminder] ?: false,
            dailyReminderTime = values[Keys.dailyReminderTime] ?: "20:30",
            pillReminder = values[Keys.pillReminder] ?: false,
            pillReminderTime = values[Keys.pillReminderTime] ?: "09:00",
            goalMode = values[Keys.goal] ?: "tracking",
            firstDayOfWeek = values[Keys.firstDay] ?: "monday",
            units = values[Keys.units] ?: "metric",
            accent = values[Keys.accent] ?: "lavender",
            lockEnabled = values[Keys.lock] ?: false,
            pinHash = values[Keys.pinHash] ?: "",
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.giftDataStore.edit { values ->
            val current = AppSettings(
                onboardingComplete = values[Keys.onboarding] ?: false,
                cycleLengthOverride = values[Keys.cycleLength] ?: 0,
                periodLengthOverride = values[Keys.periodLength] ?: 0,
                lutealDays = values[Keys.luteal] ?: 14,
                notificationsEnabled = values[Keys.notifications] ?: false,
                notificationLeadDays = values[Keys.leadDays] ?: 2,
                discreetMode = values[Keys.discreet] ?: true,
                dailyReminder = values[Keys.dailyReminder] ?: false,
                dailyReminderTime = values[Keys.dailyReminderTime] ?: "20:30",
                pillReminder = values[Keys.pillReminder] ?: false,
                pillReminderTime = values[Keys.pillReminderTime] ?: "09:00",
                goalMode = values[Keys.goal] ?: "tracking",
                firstDayOfWeek = values[Keys.firstDay] ?: "monday",
                units = values[Keys.units] ?: "metric",
                accent = values[Keys.accent] ?: "lavender",
                lockEnabled = values[Keys.lock] ?: false,
                pinHash = values[Keys.pinHash] ?: "",
            )
            val next = transform(current)
            values[Keys.onboarding] = next.onboardingComplete
            values[Keys.cycleLength] = if (next.cycleLengthOverride == 0) 0 else next.cycleLengthOverride.coerceIn(15, 90)
            values[Keys.periodLength] = next.periodLengthOverride.coerceIn(0, 15)
            values[Keys.luteal] = next.lutealDays.coerceIn(8, 20)
            values[Keys.notifications] = next.notificationsEnabled
            values[Keys.leadDays] = next.notificationLeadDays.coerceIn(1, 3)
            values[Keys.discreet] = next.discreetMode
            values[Keys.dailyReminder] = next.dailyReminder
            values[Keys.dailyReminderTime] = validTime(next.dailyReminderTime, "20:30")
            values[Keys.pillReminder] = next.pillReminder
            values[Keys.pillReminderTime] = validTime(next.pillReminderTime, "09:00")
            values[Keys.goal] = next.goalMode
            values[Keys.firstDay] = next.firstDayOfWeek
            values[Keys.units] = next.units
            values[Keys.accent] = next.accent
            values[Keys.lock] = next.lockEnabled
            values[Keys.pinHash] = next.pinHash
        }
    }

    private fun validTime(value: String, fallback: String): String {
        val parsed = runCatching { LocalTime.parse(value) }.getOrNull() ?: return fallback
        return String.format(Locale.ROOT, "%02d:%02d", parsed.hour, parsed.minute)
    }

    suspend fun clear() {
        context.giftDataStore.edit { it.clear() }
    }
}
