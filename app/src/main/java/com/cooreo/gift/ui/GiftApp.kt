package com.cooreo.gift.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cooreo.gift.R
import com.cooreo.gift.cycle.CycleDayLog
import com.cooreo.gift.cycle.CyclePeriod
import com.cooreo.gift.cycle.CyclePrediction
import com.cooreo.gift.cycle.PredictionEngine
import com.cooreo.gift.data.GiftUiState
import com.cooreo.gift.data.GiftViewModel
import com.cooreo.gift.data.PeriodEntity
import com.cooreo.gift.data.UpdateClient
import com.cooreo.gift.data.UpdateResult
import com.cooreo.gift.notifications.ReminderScheduler
import androidx.glance.appwidget.updateAll
import com.cooreo.gift.widget.GiftGlanceWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private enum class Page { HOME, CALENDAR, LOG, INSIGHTS, SETTINGS }

@Composable
fun GiftRoot(
    viewModel: GiftViewModel,
    launchFloPicker: () -> Unit,
    exportArchive: (ByteArray) -> Unit,
    requestNotificationPermission: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val importReport by viewModel.importReport.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val importError by viewModel.importError.collectAsStateWithLifecycle()
    val updateResult by viewModel.updateResult.collectAsStateWithLifecycle()
    val exportResult by viewModel.exportResult.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var page by remember { mutableStateOf(Page.HOME) }
    var today by remember { mutableStateOf(LocalDate.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    var locked by remember { mutableStateOf(false) }
    var lockInitialized by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var pinEntry by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    GiftTheme(state.settings.accent) {
        LaunchedEffect(today) {
            val now = java.time.ZonedDateTime.now()
            val nextMidnight = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
            val delayMillis = java.time.Duration.between(now, nextMidnight).toMillis().coerceAtLeast(1_000)
            kotlinx.coroutines.delay(delayMillis)
            today = LocalDate.now()
        }
        LaunchedEffect(state.loaded) {
            if (state.loaded && !lockInitialized) {
                locked = state.settings.lockEnabled && state.settings.pinHash.isNotBlank()
                lockInitialized = true
            }
        }
        DisposableEffect(lifecycleOwner, state.settings.lockEnabled, state.settings.pinHash) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) today = LocalDate.now()
                if (event == Lifecycle.Event.ON_STOP && state.settings.lockEnabled && state.settings.pinHash.isNotBlank()) {
                    locked = true
                    pinEntry = ""
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        LaunchedEffect(state.periods, state.logs, state.settings, today) {
            withContext(Dispatchers.IO) {
                ReminderScheduler.schedule(context, state.periods, state.logs, state.settings)
                runCatching { GiftGlanceWidget.updateAll(context) }
            }
        }
        LaunchedEffect(state.settings.notificationsEnabled) {
            if (state.settings.notificationsEnabled && Build.VERSION.SDK_INT >= 33) requestNotificationPermission()
        }
        LaunchedEffect(exportResult) {
            val bytes = exportResult
            if (bytes != null) {
                exportArchive(bytes)
                viewModel.consumeExport()
            }
        }
        LaunchedEffect(message) {
            message?.let { key ->
                val resource = when (key) {
                    "saved" -> R.string.saved
                    "import_saved" -> R.string.import_saved
                    "import_duplicate" -> R.string.import_duplicate
                    "deleted" -> R.string.deleted
                    else -> R.string.saved
                }
                snackbarHostState.showSnackbar(context.getString(resource))
                viewModel.clearMessage()
            }
        }

        val prediction = remember(state.periods, state.logs, state.settings, today) {
            buildPrediction(state, today)
        }
        if (!state.loaded || (state.settings.lockEnabled && state.settings.pinHash.isNotBlank() && !lockInitialized)) {
            LoadingScreen()
        } else if (locked) {
            UnlockScreen(
                pin = pinEntry,
                error = pinError,
                onPinChange = { pinEntry = it.filter(Char::isDigit).take(8); pinError = false },
                onUnlock = {
                    if (viewModel.verifyPin(pinEntry)) {
                        locked = false
                        pinError = false
                        pinEntry = ""
                    } else pinError = true
                },
            )
        } else if (!state.settings.onboardingComplete) {
            OnboardingFlow(
                viewModel = viewModel,
                state = state,
                prediction = prediction,
                importReport = importReport,
                importError = importError,
                launchFloPicker = launchFloPicker,
                onDismissImport = viewModel::dismissImport,
                onConfirmImport = { report -> viewModel.confirmFloImport(report, finishOnboarding = false) },
            )
        } else {
            NightSky(Modifier.fillMaxSize(), showDunes = page == Page.HOME) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = Color.Transparent,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopBar(page = page, onSettings = { page = Page.SETTINGS }, onBack = { page = Page.HOME })
                    },
                    bottomBar = {
                        if (page != Page.SETTINGS) {
                            GiftNavigationBar(page = page, onSelect = { page = it })
                        }
                    },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                ) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        Crossfade(
                            targetState = page,
                            animationSpec = tween(if (animationsEnabled()) 260 else 0),
                            label = "gift-pages",
                        ) { current ->
                            when (current) {
                                Page.HOME -> HomeScreen(
                                    state = state,
                                    prediction = prediction,
                                    onPeriodStarted = { viewModel.setPeriodStarted() },
                                    onPeriodEnded = { viewModel.setPeriodEnded() },
                                    onLogToday = { selectedDate = LocalDate.now(); page = Page.LOG },
                                    onOpenCalendar = { page = Page.CALENDAR },
                                )
                                Page.CALENDAR -> CalendarScreen(
                                    state = state,
                                    prediction = prediction,
                                    firstDayOfWeek = state.settings.firstDayOfWeek,
                                    onOpenLog = { selectedDate = it; page = Page.LOG },
                                    onSetPeriodDay = viewModel::setPeriodDay,
                                )
                                Page.LOG -> DailyLogScreen(
                                    state = state,
                                    date = selectedDate,
                                    onDateChange = { selectedDate = it },
                                    onSave = viewModel::saveLog,
                                    onAddCustomSymptom = viewModel::addCustomSymptom,
                                )
                                Page.INSIGHTS -> InsightsScreen(state = state, prediction = prediction)
                                Page.SETTINGS -> SettingsScreen(
                                    state = state,
                                    onBack = { page = Page.HOME },
                                    onUpdateSettings = viewModel::updateSettings,
                                    onImportFlo = launchFloPicker,
                                    onExport = viewModel::createExport,
                                    onDelete = viewModel::deleteAllData,
                                    onCheckUpdates = viewModel::checkForUpdates,
                                    onManualPeriod = { start, end ->
                                        viewModel.savePeriod(PeriodEntity(startDate = start.toString(), endDate = end.toString(), source = "manual"))
                                    },
                                    onSetPin = viewModel::savePin,
                                    onDisablePin = viewModel::disablePin,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.settings.onboardingComplete && importReport != null) {
            ImportReviewDialog(
                report = importReport!!,
                onDismiss = viewModel::dismissImport,
                onConfirm = { viewModel.confirmFloImport(importReport!!, finishOnboarding = false) },
                onCopyDebug = { copyDebug(context, importReport!!.safeDebugInfo()); scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.debug_copied)) } },
            )
        }
        if (state.settings.onboardingComplete && importError != null && importReport == null) {
            AlertDialog(
                onDismissRequest = viewModel::dismissImport,
                title = { Text(stringResource(R.string.import_error)) },
                text = { Text(stringResource(R.string.import_error)) },
                confirmButton = { TextButton(onClick = viewModel::dismissImport) { Text(stringResource(R.string.close)) } },
            )
        }
        if (isImporting) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text(stringResource(R.string.flo_report)) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.CircularProgressIndicator(color = GiftColors.accentLavender, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(stringResource(R.string.import_progress))
                    }
                },
                confirmButton = {},
            )
        }
        updateResult?.let { result ->
            when (result) {
                UpdateResult.Loading -> AlertDialog(
                    onDismissRequest = viewModel::dismissUpdateResult,
                    title = { Text(stringResource(R.string.check_updates)) },
                    text = { Text(stringResource(R.string.check_updates)) },
                    confirmButton = { TextButton(onClick = viewModel::dismissUpdateResult) { Text(stringResource(R.string.close)) } },
                )
                UpdateResult.Failure -> AlertDialog(
                    onDismissRequest = viewModel::dismissUpdateResult,
                    title = { Text(stringResource(R.string.check_updates)) },
                    text = { Text(stringResource(R.string.update_error)) },
                    confirmButton = { TextButton(onClick = viewModel::dismissUpdateResult) { Text(stringResource(R.string.close)) } },
                )
                is UpdateResult.Success -> {
                    val info = result.info
                    val currentVersion = com.cooreo.gift.BuildConfig.VERSION_NAME
                    val available = info.versionCode > com.cooreo.gift.BuildConfig.VERSION_CODE
                    AlertDialog(
                        onDismissRequest = viewModel::dismissUpdateResult,
                        title = { Text(stringResource(R.string.check_updates)) },
                        text = {
                            Column {
                                Text(if (available) stringResource(R.string.update_available, info.version) else stringResource(R.string.update_current, currentVersion))
                                if (info.changelog.isNotBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(info.changelog, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        },
                        confirmButton = {
                            if (available) TextButton(onClick = {
                                viewModel.dismissUpdateResult()
                                openDownload(context, info.apk)
                            }) { Text(stringResource(R.string.download)) }
                            else TextButton(onClick = viewModel::dismissUpdateResult) { Text(stringResource(R.string.done)) }
                        },
                        dismissButton = { TextButton(onClick = viewModel::dismissUpdateResult) { Text(stringResource(R.string.close)) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBar(page: Page, onSettings: () -> Unit, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (page == Page.SETTINGS) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), tint = GiftColors.white)
            }
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.titleLarge, color = GiftColors.white, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(48.dp))
        } else {
            Column {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = GiftColors.white, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.gift_tagline), style = MaterialTheme.typography.labelSmall, color = GiftColors.muted)
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings), tint = GiftColors.white)
            }
        }
    }
}

@Composable
private fun GiftNavigationBar(page: Page, onSelect: (Page) -> Unit) {
    NavigationBar(containerColor = GiftColors.nightBottom.copy(alpha = 0.96f), tonalElevation = 0.dp) {
        val items = listOf(
            Triple(Page.HOME, R.string.tab_home, Icons.Rounded.Home),
            Triple(Page.CALENDAR, R.string.tab_calendar, Icons.Rounded.CalendarMonth),
            Triple(Page.LOG, R.string.tab_log, Icons.Rounded.Today),
            Triple(Page.INSIGHTS, R.string.tab_insights, Icons.Rounded.Insights),
        )
        items.forEach { (item, label, icon) ->
            NavigationBarItem(
                selected = page == item,
                onClick = { onSelect(item) },
                icon = { Icon(icon, contentDescription = stringResource(label)) },
                label = { Text(stringResource(label), fontSize = 10.sp) },
            )
        }
    }
}

@Composable
private fun LoadingScreen() {
    NightSky(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            androidx.compose.material3.CircularProgressIndicator(color = GiftColors.accentLavender)
        }
    }
}

@Composable
private fun UnlockScreen(pin: String, error: Boolean, onPinChange: (String) -> Unit, onUnlock: () -> Unit) {
    NightSky(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = GiftColors.accentLavender, modifier = Modifier.size(44.dp))
            Spacer(Modifier.height(20.dp))
            Text(stringResource(R.string.unlock), color = GiftColors.white, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = onPinChange,
                label = { Text(stringResource(R.string.enter_pin)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
            )
            if (error) Text(stringResource(R.string.incorrect_pin), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(18.dp))
            Button(onClick = onUnlock, colors = ButtonDefaults.buttonColors(containerColor = GiftColors.white, contentColor = GiftColors.ink), shape = CircleShape) {
                Text(stringResource(R.string.unlock))
            }
        }
    }
}

private fun buildPrediction(state: GiftUiState, today: LocalDate): CyclePrediction = PredictionEngine.predict(
    periods = state.periods.mapNotNull { period -> runCatching {
        CyclePeriod(LocalDate.parse(period.startDate), period.endDate?.let(LocalDate::parse))
    }.getOrNull() },
    logs = state.logs.mapNotNull { log -> runCatching {
        CycleDayLog(LocalDate.parse(log.date), log.ovulationTest, log.bbt)
    }.getOrNull() },
    today = today,
    lutealDays = state.settings.lutealDays,
    cycleLengthOverride = state.settings.cycleLengthOverride,
    periodLengthOverride = state.settings.periodLengthOverride,
)

private fun copyDebug(context: Context, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Gift import diagnostics", value))
}

private fun openDownload(context: Context, url: String) {
    if (!UpdateClient.isTrustedDownloadUrl(url)) return
    val uri = runCatching { android.net.Uri.parse(url) }.getOrNull() ?: return
    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
