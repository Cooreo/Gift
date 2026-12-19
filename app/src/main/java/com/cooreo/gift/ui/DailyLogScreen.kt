package com.cooreo.gift.ui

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
import androidx.compose.material3.Slider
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.cooreo.gift.R
import com.cooreo.gift.data.DayLogEntity
import com.cooreo.gift.data.GiftUiState
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun DailyLogScreen(
    state: GiftUiState,
    date: LocalDate,
    onDateChange: (LocalDate) -> Unit,
    onSave: (DayLogEntity) -> Unit,
    onAddCustomSymptom: (String) -> Unit,
) {
    val log = state.logs.firstOrNull { it.date == date.toString() }
    var flow by remember(date, log) { mutableStateOf(log?.flow ?: "none") }
    var symptoms by remember(date, log) { mutableStateOf(log?.symptoms?.split('\u001f')?.filter(String::isNotBlank)?.toSet().orEmpty()) }
    var moods by remember(date, log) { mutableStateOf(log?.moods?.split('\u001f')?.filter(String::isNotBlank)?.toSet().orEmpty()) }
    var energy by remember(date, log) { mutableStateOf(log?.energy?.toFloat()) }
    var discharge by remember(date, log) { mutableStateOf(log?.discharge.orEmpty()) }
    var sex by remember(date, log) { mutableStateOf(log?.sex ?: false) }
    var protection by remember(date, log) { mutableStateOf(log?.protection.orEmpty()) }
    var ovulationTest by remember(date, log) { mutableStateOf(log?.ovulationTest.orEmpty()) }
    var temperature by remember(date, log) { mutableStateOf(log?.bbt?.let { if (state.settings.units == "imperial") (it * 9 / 5 + 32).toString() else it.toString() }.orEmpty()) }
    var weight by remember(date, log) { mutableStateOf(log?.weight?.let { if (state.settings.units == "imperial") (it * 2.20462).toString() else it.toString() }.orEmpty()) }
    var medication by remember(date, log) { mutableStateOf(log?.medication.orEmpty()) }
    var water by remember(date, log) { mutableStateOf(log?.water?.toString().orEmpty()) }
    var sleep by remember(date, log) { mutableStateOf(log?.sleep?.toString().orEmpty()) }
    var note by remember(date, log) { mutableStateOf(log?.note.orEmpty()) }
    var showAddSymptom by remember { mutableStateOf(false) }
    var customLabel by remember { mutableStateOf("") }
    val symptomOptions = remember(state.customSymptoms) {
        defaultSymptoms + state.customSymptoms.map { LogOption(it.label, 0) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            GlassCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { if (date.isAfter(LocalDate.MIN)) onDateChange(date.minusDays(1)) }) {
                        Text("‹  ${stringResource(R.string.date_previous)}", color = GiftColors.accentLavender)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.tab_log), color = GiftColors.white, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(formatDate(date), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { if (date.isBefore(LocalDate.now())) onDateChange(date.plusDays(1)) }, enabled = date.isBefore(LocalDate.now())) {
                        Text("${stringResource(R.string.date_next)}  ›", color = GiftColors.accentLavender)
                    }
                }
                Spacer(Modifier.height(6.dp))
                DateChoice(stringResource(R.string.today), date, onDateChange)
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.flow))
                ChipGrid(flowOptions, flow) { flow = it }
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.symptoms))
                ChipGrid(symptomOptions, symptoms) { value -> symptoms = if (value in symptoms) symptoms - value else symptoms + value }
                Spacer(Modifier.height(5.dp))
                TextButton(onClick = { showAddSymptom = true }) { Text("+ ${stringResource(R.string.custom_symptom)}", color = GiftColors.accentLavender) }
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.mood))
                ChipGrid(moodOptions, moods) { value -> moods = if (value in moods) moods - value else moods + value }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.energy_rating, energy?.roundToInt() ?: 3), color = GiftColors.white, fontWeight = FontWeight.Medium)
                Slider(value = energy ?: 3f, onValueChange = { energy = it }, valueRange = 1f..5f, steps = 3)
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.discharge))
                ChipGrid(dischargeOptions, discharge) { discharge = if (it == "none") "" else it }
                Spacer(Modifier.height(14.dp))
                SectionTitle(stringResource(R.string.sex_protection))
                SettingRow(stringResource(R.string.sex_logged)) {
                    Switch(checked = sex, onCheckedChange = { sex = it })
                }
                ChipGrid(protectionOptions, protection) { protection = if (it == "none") "" else it }
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.ovulation_test))
                ChipGrid(testOptions, ovulationTest) { ovulationTest = if (it == "none") "" else it }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = temperature,
                    onValueChange = { temperature = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("${stringResource(R.string.bbt)} (${if (state.settings.units == "imperial") "°F" else "°C"})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
            }
        }
        item {
            GlassCard {
                SectionTitle(stringResource(R.string.weight))
                OutlinedTextField(
                    value = weight,
                    onValueChange = { weight = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("${stringResource(R.string.weight)} (${if (state.settings.units == "imperial") "lb" else "kg"})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = medication,
                    onValueChange = { medication = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.medication)) },
                    placeholder = { Text(stringResource(R.string.medication_hint)) },
                    singleLine = true,
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = water,
                        onValueChange = { water = it.filter(Char::isDigit).take(2) },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.water)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = sleep,
                        onValueChange = { sleep = it.take(4) },
                        modifier = Modifier.weight(1f),
                        label = { Text(stringResource(R.string.sleep)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(2_000) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.note)) },
                    placeholder = { Text(stringResource(R.string.note_hint)) },
                    minLines = 3,
                    maxLines = 6,
                )
            }
        }
        item {
            PrimaryPill(
                text = stringResource(R.string.save),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val tempInput = temperature.toDecimalOrNull()
                    val weightInput = weight.toDecimalOrNull()
                    onSave(
                        DayLogEntity(
                            date = date.toString(),
                            flow = flow.takeIf { it != "none" && it.isNotBlank() },
                            symptoms = symptoms.joinToString("\u001f"),
                            moods = moods.joinToString("\u001f"),
                            energy = energy?.roundToInt(),
                            discharge = discharge.takeIf(String::isNotBlank),
                            sex = sex,
                            protection = protection.takeIf(String::isNotBlank),
                            ovulationTest = ovulationTest.takeIf(String::isNotBlank),
                            bbt = tempInput?.let { if (state.settings.units == "imperial") (it - 32.0) * 5.0 / 9.0 else it },
                            weight = weightInput?.let { if (state.settings.units == "imperial") it / 2.20462 else it },
                            medication = medication.takeIf(String::isNotBlank),
                            water = water.toIntOrNull(),
                            sleep = sleep.toDecimalOrNull(),
                            note = note.takeIf(String::isNotBlank),
                        ),
                    )
                },
            )
        }
    }

    if (showAddSymptom) {
        AlertDialog(
            onDismissRequest = { showAddSymptom = false },
            title = { Text(stringResource(R.string.custom_symptom)) },
            text = {
                OutlinedTextField(
                    value = customLabel,
                    onValueChange = { customLabel = it.take(60) },
                    label = { Text(stringResource(R.string.custom_symptom_hint)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (customLabel.isNotBlank()) {
                        val value = customLabel.trim()
                        onAddCustomSymptom(value)
                        symptoms = symptoms + value
                    }
                    customLabel = ""
                    showAddSymptom = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showAddSymptom = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ChipGrid(options: List<LogOption>, selected: String, onSelect: (String) -> Unit) {
    ChipGrid(options, setOf(selected), onSelect)
}

@Composable
private fun ChipGrid(options: List<LogOption>, selected: Set<String>, onToggle: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        options.chunked(3).forEach { rowOptions ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                rowOptions.forEach { option ->
                    ChoiceChip(
                        text = if (option.labelResource == 0) option.code else stringResource(option.labelResource),
                        selected = option.code in selected,
                        onClick = { onToggle(option.code) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(3 - rowOptions.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private data class LogOption(val code: String, val labelResource: Int)
private val flowOptions = listOf(
    LogOption("none", R.string.flow_none), LogOption("spotting", R.string.flow_spotting), LogOption("light", R.string.flow_light),
    LogOption("medium", R.string.flow_medium), LogOption("heavy", R.string.flow_heavy),
)
private val dischargeOptions = listOf(
    LogOption("none", R.string.discharge_none), LogOption("dry", R.string.discharge_dry), LogOption("sticky", R.string.discharge_sticky),
    LogOption("creamy", R.string.discharge_creamy), LogOption("watery", R.string.discharge_watery), LogOption("egg-white", R.string.discharge_egg_white),
)
private val testOptions = listOf(
    LogOption("none", R.string.test_none), LogOption("negative", R.string.test_negative), LogOption("positive", R.string.test_positive), LogOption("peak", R.string.test_peak),
)
private val protectionOptions = listOf(
    LogOption("none", R.string.protection_none), LogOption("condom", R.string.protection_condom), LogOption("other", R.string.protection_other),
)
private val defaultSymptoms = listOf(
    LogOption("cramps", R.string.symptom_cramps), LogOption("headache", R.string.symptom_headache), LogOption("bloating", R.string.symptom_bloating),
    LogOption("back_pain", R.string.symptom_back_pain), LogOption("breast_tenderness", R.string.symptom_breast_tenderness),
    LogOption("acne", R.string.symptom_acne), LogOption("nausea", R.string.symptom_nausea), LogOption("fatigue", R.string.symptom_fatigue),
    LogOption("insomnia", R.string.symptom_insomnia), LogOption("cravings", R.string.symptom_cravings),
    LogOption("constipation", R.string.symptom_constipation), LogOption("diarrhea", R.string.symptom_diarrhea),
    LogOption("migraine", R.string.symptom_migraine), LogOption("dizziness", R.string.symptom_dizziness),
)
private val moodOptions = listOf(
    LogOption("happy", R.string.mood_happy), LogOption("calm", R.string.mood_calm), LogOption("sad", R.string.mood_sad),
    LogOption("anxious", R.string.mood_anxious), LogOption("irritable", R.string.mood_irritable),
    LogOption("energetic", R.string.mood_energetic), LogOption("sensitive", R.string.mood_sensitive), LogOption("low", R.string.mood_low),
)

private fun String.toDecimalOrNull(): Double? = trim().replace(',', '.').toDoubleOrNull()
