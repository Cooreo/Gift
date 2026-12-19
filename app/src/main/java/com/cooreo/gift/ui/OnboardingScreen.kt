package com.cooreo.gift.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cooreo.gift.R
import com.cooreo.gift.cycle.CyclePrediction
import com.cooreo.gift.cycle.FloImportReport
import com.cooreo.gift.cycle.ManualPeriod
import com.cooreo.gift.cycle.ManualPeriodValidator
import com.cooreo.gift.data.GiftUiState
import com.cooreo.gift.data.GiftViewModel
import java.time.LocalDate

private enum class OnboardingStep { WELCOME, CHOOSE, FLO, MANUAL, PREVIEW, PREFERENCES }

@Composable
fun OnboardingFlow(
    viewModel: GiftViewModel,
    state: GiftUiState,
    prediction: CyclePrediction,
    importReport: FloImportReport?,
    importError: String?,
    launchFloPicker: () -> Unit,
    onDismissImport: () -> Unit,
    onConfirmImport: (FloImportReport) -> Unit,
) {
    var step by remember { mutableStateOf(OnboardingStep.WELCOME) }
    var manualTotal by remember { mutableStateOf(3) }
    val manualPeriods = remember { mutableStateListOf<ManualPeriod>() }
    var currentStart by remember { mutableStateOf(defaultManualStart(3, 0)) }
    var currentEnd by remember { mutableStateOf(currentStart.plusDays(4)) }
    var validationMessage by remember { mutableStateOf<Int?>(null) }
    var showFewerChoice by remember { mutableStateOf(false) }
    var luteal by remember { mutableStateOf(14) }
    var notifications by remember { mutableStateOf(false) }
    var goal by remember { mutableStateOf("tracking") }
    val context = androidx.compose.ui.platform.LocalContext.current

    NightSky(Modifier.fillMaxSize(), showDunes = step == OnboardingStep.WELCOME) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (step) {
                OnboardingStep.WELCOME -> {
                    androidx.compose.foundation.Canvas(Modifier.size(90.dp)) {
                        drawCircle(Color(0xFFFFF1D8).copy(alpha = 0.14f), radius = size.minDimension / 2)
                        drawCircle(Color(0xFFFFF2D9), radius = size.minDimension / 3)
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineMedium, color = GiftColors.white, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.gift_tagline), color = GiftColors.accentLavender, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(24.dp))
                    GlassCard {
                        Text(stringResource(R.string.welcome_privacy), color = GiftColors.white, style = MaterialTheme.typography.bodyLarge)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.disclaimer_short), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(28.dp))
                    PrimaryPill(stringResource(R.string.continue_button), Modifier.fillMaxWidth()) { step = OnboardingStep.CHOOSE }
                    TextButton(onClick = { viewModel.completeOnboarding(goal, luteal, notifications) }) {
                        Text(stringResource(R.string.skip_setup), color = GiftColors.muted)
                    }
                }
                OnboardingStep.CHOOSE -> {
                    Text(stringResource(R.string.start_title), style = MaterialTheme.typography.headlineSmall, color = GiftColors.white, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(22.dp))
                    StartOption(R.string.start_flo, R.string.flo_instructions_title) {
                        step = OnboardingStep.FLO
                    }
                    StartOption(R.string.start_manual, R.string.manual_intro) {
                        manualTotal = 3
                        manualPeriods.clear()
                        currentStart = defaultManualStart(3, 0)
                        currentEnd = currentStart.plusDays(4)
                        step = OnboardingStep.MANUAL
                    }
                    StartOption(R.string.start_fresh, R.string.start_fresh_detail) {
                        step = OnboardingStep.PREFERENCES
                    }
                    TextButton(onClick = { step = OnboardingStep.WELCOME }) { Text(stringResource(R.string.back), color = GiftColors.muted) }
                }
                OnboardingStep.FLO -> {
                    Text(stringResource(R.string.flo_instructions_title), style = MaterialTheme.typography.headlineSmall, color = GiftColors.white, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(14.dp))
                    GlassCard { Text(stringResource(R.string.flo_instructions), color = GiftColors.white, style = MaterialTheme.typography.bodyMedium) }
                    Spacer(Modifier.height(18.dp))
                    PrimaryPill(stringResource(R.string.choose_zip), Modifier.fillMaxWidth(), launchFloPicker)
                    TextButton(onClick = { step = OnboardingStep.CHOOSE }) { Text(stringResource(R.string.back), color = GiftColors.muted) }
                }
                OnboardingStep.MANUAL -> {
                    Text(stringResource(R.string.manual_title), style = MaterialTheme.typography.headlineSmall, color = GiftColors.white, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(7.dp))
                    Text(stringResource(R.string.manual_intro), color = GiftColors.muted, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(18.dp))
                    GlassCard {
                        Text(stringResource(R.string.period_number, manualPeriods.size + 1, manualTotal), color = GiftColors.accentLavender, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(13.dp))
                        DateChoice(stringResource(R.string.period_start), currentStart, { value ->
                            currentStart = value
                            if (currentEnd.isBefore(value)) currentEnd = value
                        })
                        Spacer(Modifier.height(9.dp))
                        DateChoice(stringResource(R.string.period_end), currentEnd, { currentEnd = it })
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.manual_length_default), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    validationMessage?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
                    Spacer(Modifier.height(12.dp))
                    PrimaryPill(stringResource(R.string.next), Modifier.fillMaxWidth()) {
                        val candidate = ManualPeriod(currentStart, currentEnd)
                        val validation = ManualPeriodValidator.validate(manualPeriods + candidate)
                        if (!validation.isValid) {
                            validationMessage = validation.errors.first().toResource()
                        } else {
                            validationMessage = if (validation.warnings.isNotEmpty()) R.string.manual_warning_length else null
                            manualPeriods += candidate
                            if (manualPeriods.size >= manualTotal) step = OnboardingStep.PREVIEW
                            else {
                                currentStart = manualPeriods.last().startDate.plusDays(28)
                                currentEnd = currentStart.plusDays(4)
                            }
                        }
                    }
                    TextButton(onClick = { showFewerChoice = true }) {
                        Text(stringResource(R.string.remember_fewer), color = GiftColors.accentLavender)
                    }
                    TextButton(onClick = { step = OnboardingStep.CHOOSE }) { Text(stringResource(R.string.back), color = GiftColors.muted) }
                }
                OnboardingStep.PREVIEW -> {
                    val validation = ManualPeriodValidator.validate(manualPeriods)
                    val average = validation.averageCycleLength
                    Text(
                        stringResource(if (average != null) R.string.manual_preview else R.string.manual_estimate_cycle, average ?: 28),
                        style = MaterialTheme.typography.headlineSmall,
                        color = GiftColors.white,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    GlassCard {
                        Text(stringResource(R.string.manual_preview_explainer, manualPeriods.size), color = GiftColors.white)
                        Spacer(Modifier.height(12.dp))
                        Text(stringResource(R.string.confidence_low), color = GiftColors.accentLavender, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.manual_low_confidence), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                        if (validation.warnings.isNotEmpty()) {
                            Spacer(Modifier.height(9.dp))
                            Text(stringResource(R.string.manual_warning_length), color = GiftColors.ovulation, style = MaterialTheme.typography.bodySmall)
                        }
                        manualPeriods.forEachIndexed { index, period ->
                            Spacer(Modifier.height(5.dp))
                            Text("${index + 1}. ${formatDate(period.startDate)} – ${formatDate(period.endDate)}", color = GiftColors.muted)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    PrimaryPill(stringResource(R.string.continue_button), Modifier.fillMaxWidth()) {
                        viewModel.saveManualPeriods(manualPeriods.toList())
                        step = OnboardingStep.PREFERENCES
                    }
                    TextButton(onClick = { step = OnboardingStep.MANUAL }) { Text(stringResource(R.string.back), color = GiftColors.muted) }
                }
                OnboardingStep.PREFERENCES -> {
                    Text(stringResource(R.string.preferences_title), style = MaterialTheme.typography.headlineSmall, color = GiftColors.white, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(18.dp))
                    GlassCard {
                        Text(stringResource(R.string.luteal_length), color = GiftColors.white, fontWeight = FontWeight.Medium)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { luteal = (luteal - 1).coerceAtLeast(8) }) { Text("−", color = GiftColors.accentLavender) }
                            Text("$luteal ${stringResource(R.string.days)}", color = GiftColors.white, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { luteal = (luteal + 1).coerceAtMost(20) }) { Text("+", color = GiftColors.accentLavender) }
                        }
                        SettingRow(stringResource(R.string.notifications_enabled), stringResource(R.string.notification_permission_note)) {
                            androidx.compose.material3.Switch(checked = notifications, onCheckedChange = { notifications = it })
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.goal_mode), color = GiftColors.white, fontWeight = FontWeight.Medium)
                        ChipRow(
                            items = listOf("tracking" to R.string.goal_tracking, "conceive" to R.string.goal_conceive, "awareness" to R.string.goal_awareness),
                            selected = goal,
                            onSelect = { goal = it },
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(stringResource(R.string.goal_note), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(18.dp))
                    PrimaryPill(stringResource(R.string.continue_button), Modifier.fillMaxWidth()) {
                        viewModel.completeOnboarding(goal, luteal, notifications)
                    }
                }
            }
        }
    }

    if (importReport != null) {
        ImportReviewDialog(
            report = importReport,
            onDismiss = onDismissImport,
            onConfirm = {
                onConfirmImport(importReport)
                step = OnboardingStep.PREFERENCES
            },
            onCopyDebug = { copySafeDebug(context, importReport) },
        )
    } else if (importError != null && importError != "unrecognized") {
        AlertDialog(
            onDismissRequest = onDismissImport,
            title = { Text(stringResource(R.string.import_error)) },
            text = { Text(stringResource(R.string.import_error)) },
            confirmButton = { TextButton(onClick = onDismissImport) { Text(stringResource(R.string.close)) } },
        )
    }
    if (showFewerChoice) {
        AlertDialog(
            onDismissRequest = { showFewerChoice = false },
            title = { Text(stringResource(R.string.remember_fewer)) },
            text = { Text(stringResource(R.string.manual_fewer_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    val remembered = manualPeriods.takeLast(1).toList()
                    manualPeriods.clear()
                    manualPeriods.addAll(remembered)
                    manualTotal = 1
                    showFewerChoice = false
                    if (manualPeriods.isNotEmpty()) step = OnboardingStep.PREVIEW else {
                        currentStart = defaultManualStart(1, 0)
                        currentEnd = currentStart.plusDays(4)
                        step = OnboardingStep.MANUAL
                    }
                }) { Text("1") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        val remembered = manualPeriods.takeLast(2).toList()
                        manualPeriods.clear()
                        manualPeriods.addAll(remembered)
                        manualTotal = 2
                        showFewerChoice = false
                        if (manualPeriods.size >= 2) step = OnboardingStep.PREVIEW else {
                            currentStart = manualPeriods.lastOrNull()?.startDate?.plusDays(28) ?: defaultManualStart(2, 0)
                            currentEnd = currentStart.plusDays(4)
                            step = OnboardingStep.MANUAL
                        }
                    }) { Text("2") }
                    TextButton(onClick = { showFewerChoice = false }) { Text(stringResource(R.string.cancel)) }
                }
            },
        )
    }
}

@Composable
private fun StartOption(title: Int, description: Int, onClick: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
            Text(stringResource(title), color = GiftColors.white, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(5.dp))
            Text(stringResource(description), color = GiftColors.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ImportReviewDialog(
    report: FloImportReport,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onCopyDebug: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.flo_report)) },
        text = {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                if (report.recognized) {
                    Text(
                        stringResource(R.string.flo_report_counts, report.periods.size, report.cycleCount, report.dayLogs.size, report.symptomLogCount, report.noteCount),
                        color = GiftColors.ink,
                    )
                    report.dateRange?.let { range ->
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.date_range, formatDate(range.first), formatDate(range.second)), color = GiftColors.mutedDark)
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(stringResource(R.string.import_preserved_raw, report.rawRecords.size), color = GiftColors.mutedDark, style = MaterialTheme.typography.bodySmall)
                    if (report.skippedReasons.isNotEmpty()) {
                        Spacer(Modifier.height(9.dp))
                        Text(stringResource(R.string.skipped_items), fontWeight = FontWeight.SemiBold, color = GiftColors.ink)
                        report.skippedReasons.take(8).forEach { reason -> Text("• $reason", color = GiftColors.mutedDark, style = MaterialTheme.typography.bodySmall) }
                    }
                } else {
                    Text(stringResource(R.string.nothing_found), color = GiftColors.ink)
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.debug_privacy_note), color = GiftColors.mutedDark, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            if (report.recognized) TextButton(onClick = onConfirm) { Text(stringResource(R.string.confirm_import)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onCopyDebug) { Text(stringResource(R.string.copy_debug)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
            }
        },
    )
}

private fun copySafeDebug(context: android.content.Context, report: FloImportReport) {
    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Gift import diagnostics", report.safeDebugInfo()))
}

private fun defaultManualStart(total: Int, index: Int): LocalDate = LocalDate.now().minusDays((total - index).toLong() * 28L)

private fun com.cooreo.gift.cycle.ManualValidationError.toResource(): Int = when (this) {
    com.cooreo.gift.cycle.ManualValidationError.FUTURE_DATE -> R.string.manual_validation_future
    com.cooreo.gift.cycle.ManualValidationError.END_BEFORE_START -> R.string.manual_validation_end
    com.cooreo.gift.cycle.ManualValidationError.OUT_OF_ORDER, com.cooreo.gift.cycle.ManualValidationError.OVERLAP -> R.string.manual_validation_order
    com.cooreo.gift.cycle.ManualValidationError.EMPTY -> R.string.manual_validation_order
}
