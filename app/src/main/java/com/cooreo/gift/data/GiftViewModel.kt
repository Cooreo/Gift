package com.cooreo.gift.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cooreo.gift.cycle.FloImportReport
import com.cooreo.gift.cycle.FloImporter
import com.cooreo.gift.cycle.ManualPeriod
import com.cooreo.gift.cycle.ManualPeriodValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.time.LocalDate


data class GiftUiState(
    val periods: List<PeriodEntity> = emptyList(),
    val logs: List<DayLogEntity> = emptyList(),
    val customSymptoms: List<CustomSymptomEntity> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val loaded: Boolean = false,
)

class GiftViewModel(application: Application) : AndroidViewModel(application) {
    private val database = GiftDatabase.getInstance(application)
    private val repository = GiftRepository(database)
    private val settingStore = SettingsStore(application)

    val state: StateFlow<GiftUiState> = combine(
        repository.periods,
        repository.logs,
        repository.customSymptoms,
        settingStore.settings,
    ) { periods, logs, symptoms, settings ->
        GiftUiState(periods, logs, symptoms, settings, loaded = true)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GiftUiState())

    private val _importReport = MutableStateFlow<FloImportReport?>(null)
    val importReport: StateFlow<FloImportReport?> = _importReport
    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting
    private val _importError = MutableStateFlow<String?>(null)
    val importError: StateFlow<String?> = _importError
    private val _updateResult = MutableStateFlow<UpdateResult?>(null)
    val updateResult: StateFlow<UpdateResult?> = _updateResult
    private val _exportResult = MutableStateFlow<ByteArray?>(null)
    val exportResult: StateFlow<ByteArray?> = _exportResult
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun savePeriod(period: PeriodEntity) {
        viewModelScope.launch {
            repository.savePeriod(period)
            _message.value = "saved"
        }
    }

    fun saveManualPeriods(periods: List<ManualPeriod>) {
        val validation = ManualPeriodValidator.validate(periods)
        if (!validation.isValid) return
        viewModelScope.launch {
            repository.savePeriods(periods.map { period ->
                PeriodEntity(
                    startDate = period.startDate.toString(),
                    endDate = period.endDate.toString(),
                    source = "manual",
                )
            })
        }
    }

    fun saveLog(log: DayLogEntity) {
        val logDate = runCatching { LocalDate.parse(log.date) }.getOrNull() ?: return
        if (logDate.isAfter(LocalDate.now())) return
        viewModelScope.launch {
            repository.saveLog(log)
            _message.value = "saved"
        }
    }

    fun setPeriodStarted(date: LocalDate = LocalDate.now()) {
        viewModelScope.launch { repository.startPeriod(date) }
    }

    fun setPeriodEnded(date: LocalDate = LocalDate.now()) {
        viewModelScope.launch { repository.endCurrentPeriod(date) }
    }

    fun setPeriodDay(date: LocalDate, enabled: Boolean) {
        viewModelScope.launch { repository.setPeriodDay(date, enabled) }
    }

    fun deletePeriod(id: Long) {
        viewModelScope.launch { repository.deletePeriod(id) }
    }

    fun deleteLog(date: String) {
        viewModelScope.launch { repository.deleteLog(date) }
    }

    fun addCustomSymptom(label: String) {
        viewModelScope.launch { repository.addCustomSymptom(label) }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingStore.update(transform) }
    }

    fun completeOnboarding(goal: String, lutealDays: Int, notificationsEnabled: Boolean) {
        viewModelScope.launch {
            settingStore.update {
                it.copy(
                    onboardingComplete = true,
                    goalMode = goal,
                    lutealDays = lutealDays.coerceIn(8, 20),
                    notificationsEnabled = notificationsEnabled,
                )
            }
        }
    }

    fun importFloZip(fileName: String, bytes: ByteArray) {
        viewModelScope.launch {
            _importError.value = null
            _isImporting.value = true
            try {
                val report = withContext(Dispatchers.IO) { FloImporter.parse(bytes, fileName) }
                _importReport.value = report
                if (!report.recognized) _importError.value = "unrecognized"
            } catch (_: Exception) {
                _importReport.value = null
                _importError.value = "read_error"
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun confirmFloImport(report: FloImportReport, finishOnboarding: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val inserted = repository.saveFloImport(report)
            withContext(Dispatchers.Main) {
                _importReport.value = null
                _importError.value = null
                _message.value = if (inserted) "import_saved" else "import_duplicate"
                if (finishOnboarding) {
                    settingStore.update { it.copy(onboardingComplete = true) }
                }
            }
        }
    }

    fun dismissImport() {
        _importReport.value = null
        _importError.value = null
    }

    fun checkForUpdates() {
        viewModelScope.launch {
            _updateResult.value = UpdateResult.Loading
            _updateResult.value = try {
                UpdateResult.Success(withContext(Dispatchers.IO) { UpdateClient.fetch() })
            } catch (_: Exception) {
                UpdateResult.Failure
            }
        }
    }

    fun dismissUpdateResult() { _updateResult.value = null }

    fun createExport() {
        viewModelScope.launch {
            _exportResult.value = withContext(Dispatchers.IO) {
                ExportArchive.create(repository.exportSnapshot())
            }
        }
    }

    fun consumeExport() { _exportResult.value = null }

    fun deleteAllData() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteAll()
            settingStore.clear()
            _message.value = "deleted"
        }
    }

    fun savePin(pin: String) {
        val hash = sha256(pin)
        updateSettings { it.copy(lockEnabled = true, pinHash = hash) }
    }

    fun disablePin() {
        updateSettings { it.copy(lockEnabled = false, pinHash = "") }
    }

    fun verifyPin(pin: String): Boolean = state.value.settings.pinHash == sha256(pin)

    fun clearMessage() { _message.value = null }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
}

data class UpdateInfo(
    val version: String,
    val versionCode: Int,
    val apk: String,
    val changelog: String,
)

sealed interface UpdateResult {
    data object Loading : UpdateResult
    data class Success(val info: UpdateInfo) : UpdateResult
    data object Failure : UpdateResult
}
