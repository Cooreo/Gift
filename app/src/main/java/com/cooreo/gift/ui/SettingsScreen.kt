package com.cooreo.gift.ui

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cooreo.gift.R
import com.cooreo.gift.data.AppSettings
import com.cooreo.gift.data.GiftUiState
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

@Composable
fun SettingsScreen(
    state: GiftUiState,
    onBack: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onImportFlo: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
    onCheckUpdates: () -> Unit,
    onManualPeriod: (LocalDate, LocalDate) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: () -> Unit,
) {
    val settings = state.settings
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var showManualPeriod by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.settings_cycles))
                NumberSetting(
                    title = stringResource(R.string.cycle_length_override),
                    value = settings.cycleLengthOverride,
                    range = 0..90,
                    manualMinimum = 15,
                    onChange = { value -> onUpdateSettings { it.copy(cycleLengthOverride = value) } },
                )
                NumberSetting(
                    title = stringResource(R.string.period_length_override),
                    value = settings.periodLengthOverride,
                    range = 0..15,
                    manualMinimum = 1,
                    onChange = { value -> onUpdateSettings { it.copy(periodLengthOverride = value) } },
                )
                NumberSetting(
                    title = stringResource(R.string.luteal_days),
                    value = settings.lutealDays,
                    range = 8..20,
                    onChange = { value -> onUpdateSettings { it.copy(lutealDays = value) } },
                )
                NumberSetting(
                    title = stringResource(R.string.reminder_lead),
                    value = settings.notificationLeadDays,
                    range = 1..3,
                    onChange = { value -> onUpdateSettings { it.copy(notificationLeadDays = value) } },
                    suffix = stringResource(R.string.days),
                )
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.notifications_enabled))
                SettingRow(stringResource(R.string.notifications_enabled), stringResource(R.string.notification_permission_note)) {
                    Switch(checked = settings.notificationsEnabled, onCheckedChange = { enabled -> onUpdateSettings { it.copy(notificationsEnabled = enabled) } })
                }
                SettingRow(stringResource(R.string.discreet_mode), stringResource(R.string.discreet_mode_note)) {
                    Switch(checked = settings.discreetMode, onCheckedChange = { enabled -> onUpdateSettings { it.copy(discreetMode = enabled) } })
                }
                SettingRow(stringResource(R.string.daily_reminder), settings.dailyReminderTime) {
                    Switch(checked = settings.dailyReminder, onCheckedChange = { enabled -> onUpdateSettings { it.copy(dailyReminder = enabled) } })
                }
                TimeChoice(settings.dailyReminderTime, stringResource(R.string.daily_reminder_time)) { time -> onUpdateSettings { it.copy(dailyReminderTime = time) } }
                SettingRow(stringResource(R.string.pill_reminder), settings.pillReminderTime) {
                    Switch(checked = settings.pillReminder, onCheckedChange = { enabled -> onUpdateSettings { it.copy(pillReminder = enabled) } })
                }
                TimeChoice(settings.pillReminderTime, stringResource(R.string.pill_reminder_time)) { time -> onUpdateSettings { it.copy(pillReminderTime = time) } }
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.goal_mode))
                ChipRow(
                    items = listOf(
                        "tracking" to R.string.goal_tracking,
                        "conceive" to R.string.goal_conceive,
                        "awareness" to R.string.goal_awareness,
                    ),
                    selected = settings.goalMode,
                    onSelect = { value -> onUpdateSettings { it.copy(goalMode = value) } },
                )
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.goal_note), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.accent_color))
                ChipRow(
                    items = listOf(
                        "lavender" to R.string.accent_lavender,
                        "rose" to R.string.accent_rose,
                        "mint" to R.string.accent_mint,
                    ),
                    selected = settings.accent,
                    onSelect = { value -> onUpdateSettings { it.copy(accent = value) } },
                )
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.first_day_week), color = GiftColors.white, fontWeight = FontWeight.Medium)
                ChipRow(
                    items = listOf("monday" to R.string.monday, "sunday" to R.string.sunday),
                    selected = settings.firstDayOfWeek,
                    onSelect = { value -> onUpdateSettings { it.copy(firstDayOfWeek = value) } },
                )
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.units), color = GiftColors.white, fontWeight = FontWeight.Medium)
                ChipRow(
                    items = listOf("metric" to R.string.metric, "imperial" to R.string.imperial),
                    selected = settings.units,
                    onSelect = { value -> onUpdateSettings { it.copy(units = value) } },
                )
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.app_lock))
                SettingRow(stringResource(R.string.app_lock), stringResource(if (settings.lockEnabled) R.string.lock_enabled_note else R.string.lock_disabled_note)) {
                    Switch(
                        checked = settings.lockEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) showPinDialog = true else onDisablePin()
                        },
                    )
                }
                if (settings.lockEnabled) {
                    TextButton(onClick = { showPinDialog = true }) { Text(stringResource(R.string.change_pin), color = GiftColors.accentLavender) }
                }
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.data_tools))
                ActionRow(stringResource(R.string.import_again), onImportFlo)
                ActionRow(stringResource(R.string.manual_import), { showManualPeriod = true })
                ActionRow(stringResource(R.string.export_data), onExport)
                ActionRow(stringResource(R.string.delete_data), { showDeleteConfirm = true }, destructive = true)
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.about))
                Text(stringResource(R.string.about_privacy), color = GiftColors.white, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.about_disclaimer), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                ActionRow(stringResource(R.string.check_updates), onCheckUpdates)
                Text(stringResource(R.string.current_version, com.cooreo.gift.BuildConfig.VERSION_NAME), color = GiftColors.muted, style = MaterialTheme.typography.labelSmall)
            }
        }
        item { Spacer(Modifier.height(18.dp)) }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.delete_confirm_title)) },
            text = { Text(stringResource(R.string.delete_confirm_message)) },
            confirmButton = {
                TextButton(onClick = { showDeleteConfirm = false; onDelete() }) { Text(stringResource(R.string.delete_data), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (showPinDialog) {
        PinSetupDialog(
            onDismiss = { showPinDialog = false },
            onSave = { pin -> onSetPin(pin); showPinDialog = false },
        )
    }
    if (showManualPeriod) {
        ManualPeriodDialog(
            onDismiss = { showManualPeriod = false },
            onSave = { start, end -> onManualPeriod(start, end); showManualPeriod = false },
        )
    }
}

@Composable
private fun NumberSetting(
    title: String,
    value: Int,
    range: IntRange,
    manualMinimum: Int = range.first,
    suffix: String? = null,
    onChange: (Int) -> Unit,
) {
    val displaySuffix = suffix ?: stringResource(R.string.days)
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(title, color = GiftColors.white, style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(
                onClick = {
                    val next = if (range.first == 0 && value <= manualMinimum) 0 else (value - 1).coerceAtLeast(range.first)
                    onChange(next)
                },
                enabled = value > range.first,
            ) { Text("−", color = GiftColors.accentLavender, fontSize = 22.sp) }
            Text(if (value == 0) stringResource(R.string.automatic) else "$value $displaySuffix", color = GiftColors.muted, fontWeight = FontWeight.SemiBold)
            TextButton(
                onClick = { onChange(if (value < manualMinimum) manualMinimum else (value + 1).coerceAtMost(range.last)) },
                enabled = value < range.last,
            ) { Text("+", color = GiftColors.accentLavender, fontSize = 22.sp) }
        }
    }
}

@Composable
fun ChipRow(items: List<Pair<String, Int>>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (value, label) ->
            ChoiceChip(stringResource(label), selected == value, { onSelect(value) }, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun TimeChoice(time: String, label: String, onChange: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    TextButton(onClick = {
        val parsed = runCatching { LocalTime.parse(time) }.getOrDefault(LocalTime.of(20, 30))
        TimePickerDialog(context, { _, hour, minute -> onChange(String.format(Locale.ROOT, "%02d:%02d", hour, minute)) }, parsed.hour, parsed.minute, true).show()
    }, modifier = Modifier.fillMaxWidth()) {
        Text("$label · $time", color = GiftColors.accentLavender)
    }
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit, destructive: Boolean = false) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(label, color = if (destructive) MaterialTheme.colorScheme.error else GiftColors.white)
    }
}

@Composable
private fun PinSetupDialog(onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var mismatch by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_pin)) },
        text = {
            Column {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter(Char::isDigit).take(8); mismatch = false },
                    label = { Text(stringResource(R.string.pin_hint)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = confirmation,
                    onValueChange = { confirmation = it.filter(Char::isDigit).take(8); mismatch = false },
                    label = { Text(stringResource(R.string.confirm_pin)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                )
                if (mismatch) Text(stringResource(R.string.pin_mismatch), color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (pin.length in 4..8 && pin == confirmation) onSave(pin) else mismatch = true
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ManualPeriodDialog(onDismiss: () -> Unit, onSave: (LocalDate, LocalDate) -> Unit) {
    var start by remember { mutableStateOf(LocalDate.now().minusDays(4)) }
    var end by remember { mutableStateOf(LocalDate.now()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manual_period_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateChoice(stringResource(R.string.period_start), start, { value -> start = value; if (end.isBefore(value)) end = value }, LocalDate.now())
                DateChoice(stringResource(R.string.period_end), end, { end = it }, LocalDate.now())
            }
        },
        confirmButton = { TextButton(onClick = { if (!end.isBefore(start)) onSave(start, end) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
