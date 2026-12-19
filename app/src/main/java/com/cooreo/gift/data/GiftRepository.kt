package com.cooreo.gift.data

import androidx.room.withTransaction
import com.cooreo.gift.cycle.FloImportReport
import com.cooreo.gift.cycle.ImportedDayLog
import com.cooreo.gift.cycle.ImportedPeriod
import com.cooreo.gift.cycle.ImportedRawRecord
import com.google.gson.Gson
import kotlinx.coroutines.flow.Flow
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class GiftRepository(private val database: GiftDatabase) {
    private val dao = database.giftDao()
    val periods: Flow<List<PeriodEntity>> = dao.observePeriods()
    val logs: Flow<List<DayLogEntity>> = dao.observeLogs()
    val customSymptoms: Flow<List<CustomSymptomEntity>> = dao.observeCustomSymptoms()

    suspend fun getPeriods(): List<PeriodEntity> = dao.getPeriods()
    suspend fun getLogs(): List<DayLogEntity> = dao.getLogs()
    suspend fun getLog(date: LocalDate): DayLogEntity? = dao.getLog(date.toString())
    suspend fun deletePeriod(id: Long) = database.withTransaction { dao.deletePeriod(id) }
    suspend fun deleteLog(date: String) = database.withTransaction { dao.deleteLog(date) }
    suspend fun savePeriod(period: PeriodEntity) = database.withTransaction {
        savePeriodInsideTransaction(period)
    }

    suspend fun savePeriods(periods: List<PeriodEntity>) = database.withTransaction {
        periods.forEach { savePeriodInsideTransaction(it) }
    }

    private suspend fun savePeriodInsideTransaction(period: PeriodEntity) {
        val start = LocalDate.parse(period.startDate)
        val end = period.endDate?.let(LocalDate::parse) ?: start
        val today = LocalDate.now()
        if (end.isBefore(start) || start.isAfter(today) || end.isAfter(today)) return

        val all = dao.getPeriods()
        val current = all.firstOrNull { period.id > 0 && it.id == period.id }
        val overlapping = linkedMapOf<Long, PeriodEntity>()
        var mergedStart = start
        var mergedEnd = end
        var expanded: Boolean
        do {
            expanded = false
            all.forEach { saved ->
                if (saved.id == current?.id || saved.id in overlapping) return@forEach
                val savedStart = LocalDate.parse(saved.startDate)
                val savedEnd = saved.endDate?.let(LocalDate::parse)?.let { maxOf(it, savedStart) } ?: maxOf(savedStart, today)
                if (!mergedStart.isAfter(savedEnd) && !mergedEnd.isBefore(savedStart)) {
                    overlapping[saved.id] = saved
                    mergedStart = minOf(mergedStart, savedStart)
                    mergedEnd = maxOf(mergedEnd, savedEnd)
                    expanded = true
                }
            }
        } while (expanded)

        if (overlapping.isEmpty()) {
            val id = current?.id ?: all.firstOrNull { it.startDate == period.startDate }?.id ?: 0
            dao.upsertPeriod(period.copy(id = id))
            return
        }

        val survivor = current ?: overlapping.values.first()
        overlapping.values.filter { it.id != survivor.id }.forEach { dao.deletePeriod(it.id) }
        val source = when {
            period.source == "flo" || survivor.source == "flo" || overlapping.values.any { it.source == "flo" } -> "flo"
            current != null -> period.source
            else -> survivor.source
        }
        val importedAt = survivor.importedAt
            ?: overlapping.values.firstNotNullOfOrNull { it.importedAt }
            ?: period.importedAt
        dao.upsertPeriod(survivor.copy(
            startDate = mergedStart.toString(),
            endDate = mergedEnd.toString(),
            source = source,
            importedAt = importedAt,
        ))
    }
    suspend fun saveLog(log: DayLogEntity) {
        val date = runCatching { LocalDate.parse(log.date) }.getOrNull() ?: return
        if (date.isAfter(LocalDate.now())) return
        dao.upsertLog(log)
    }

    suspend fun addCustomSymptom(label: String) {
        if (label.isNotBlank()) dao.insertCustomSymptom(CustomSymptomEntity(label = label.trim().take(60)))
    }

    suspend fun startPeriod(date: LocalDate) {
        if (date.isAfter(LocalDate.now())) return
        dao.insertPeriodIfMissing(PeriodEntity(startDate = date.toString(), source = "app"))
    }

    suspend fun endCurrentPeriod(date: LocalDate) {
        if (date.isAfter(LocalDate.now())) return
        val open = dao.getPeriods().lastOrNull { it.endDate == null && !LocalDate.parse(it.startDate).isAfter(date) }
        if (open != null) dao.upsertPeriod(open.copy(endDate = date.toString()))
    }

    suspend fun setPeriodDay(date: LocalDate, isPeriodDay: Boolean) {
        val today = LocalDate.now()
        if (date.isAfter(today)) return
        database.withTransaction {
            val all = dao.getPeriods().sortedBy { it.startDate }
            fun startOf(period: PeriodEntity) = LocalDate.parse(period.startDate)
            fun endOf(period: PeriodEntity): LocalDate {
                val start = startOf(period)
                return period.endDate?.let(LocalDate::parse) ?: maxOf(start, today)
            }

            val dateText = date.toString()
            val containing = all.firstOrNull { period -> date >= startOf(period) && date <= endOf(period) }
            if (isPeriodDay) {
                if (containing != null) return@withTransaction
                val previous = all.lastOrNull { endOf(it).plusDays(1) == date }
                val next = all.firstOrNull { startOf(it).minusDays(1) == date }
                when {
                    previous != null && next != null -> {
                        dao.deletePeriod(previous.id)
                        dao.deletePeriod(next.id)
                        dao.insertPeriodIfMissing(previous.copy(id = 0, endDate = next.endDate ?: next.startDate))
                    }
                    previous != null -> dao.upsertPeriod(previous.copy(endDate = dateText))
                    next != null -> dao.upsertPeriod(next.copy(startDate = dateText))
                    else -> dao.insertPeriodIfMissing(PeriodEntity(startDate = dateText, endDate = dateText, source = "manual"))
                }
            } else if (containing != null) {
                val start = startOf(containing)
                val end = endOf(containing)
                when {
                    start == end -> dao.deletePeriod(containing.id)
                    date == start -> dao.upsertPeriod(containing.copy(startDate = date.plusDays(1).toString()))
                    date == end -> dao.upsertPeriod(containing.copy(endDate = date.minusDays(1).toString()))
                    else -> {
                        dao.upsertPeriod(containing.copy(endDate = date.minusDays(1).toString()))
                        dao.insertPeriodIfMissing(containing.copy(id = 0, startDate = date.plusDays(1).toString()))
                    }
                }
            }
        }
    }

    suspend fun saveFloImport(report: FloImportReport): Boolean {
        val import = ImportRecordEntity(
            sourceName = report.sourceName,
            importedAt = report.importedAt,
            contentHash = report.contentHash,
            periodsCount = report.periods.size,
            logsCount = report.dayLogs.size,
        )
        return database.withTransaction {
            if (dao.insertImportRecord(import) < 0) return@withTransaction false
            report.periods.forEach { imported ->
                savePeriodInsideTransaction(imported.toEntity(report.importedAt))
            }
            val today = LocalDate.now()
            dao.insertLogsIfMissing(report.dayLogs.filterNot { it.date.isAfter(today) }.map { it.toEntity() })
            dao.insertRawImports(report.rawRecords.map { it.toEntity(report.contentHash) })
            true
        }
    }

    suspend fun exportSnapshot(): ExportSnapshot = ExportSnapshot(
        exportedAt = System.currentTimeMillis(),
        periods = dao.getPeriods(),
        dayLogs = dao.getLogs(),
        customSymptoms = dao.getCustomSymptoms(),
        importRecords = dao.getImportRecords(),
        rawImports = dao.getRawImports(),
    )

    suspend fun deleteAll() = database.withTransaction {
        dao.clearRawImports()
        dao.clearImportRecords()
        dao.clearCustomSymptoms()
        dao.clearLogs()
        dao.clearPeriods()
    }
}

private fun ImportedPeriod.toEntity(importedAt: Long) = PeriodEntity(
    startDate = startDate.toString(),
    endDate = endDate.toString(),
    source = "flo",
    importedAt = importedAt,
)

private fun ImportedDayLog.toEntity() = DayLogEntity(
    date = date.toString(),
    flow = flow,
    symptoms = symptoms.joinToString("\u001f"),
    moods = moods.joinToString("\u001f"),
    energy = energy,
    discharge = discharge,
    sex = sex,
    protection = protection,
    ovulationTest = ovulationTest,
    bbt = bbtCelsius,
    weight = weight,
    medication = medication,
    water = water,
    sleep = sleep,
    note = note,
)

private fun ImportedRawRecord.toEntity(contentHash: String) = RawImportEntity(
    contentHash = contentHash,
    entryName = entryName,
    recordIndex = recordIndex,
    fields = fieldNames.joinToString("\u001f"),
    payload = payload,
)

data class ExportSnapshot(
    val exportedAt: Long,
    val periods: List<PeriodEntity>,
    val dayLogs: List<DayLogEntity>,
    val customSymptoms: List<CustomSymptomEntity>,
    val importRecords: List<ImportRecordEntity>,
    val rawImports: List<RawImportEntity>,
)

object ExportArchive {
    private val gson = Gson()

    fun create(snapshot: ExportSnapshot): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            val json = gson.toJson(snapshot)
            zip.putEntry("gift-export.json", json)
            zip.putEntry("periods.csv", csv(
                listOf(listOf("start_date", "end_date", "source", "imported_at")) + snapshot.periods.map { period ->
                    listOf(period.startDate, period.endDate.orEmpty(), period.source, period.importedAt?.toString().orEmpty())
                },
            ))
            zip.putEntry("day_logs.csv", csv(
                listOf(listOf(
                    "date", "flow", "symptoms", "moods", "energy", "discharge", "sex", "protection", "ovulation_test",
                    "bbt_celsius", "weight", "medication", "water", "sleep_hours", "note",
                )) + snapshot.dayLogs.map { log ->
                    listOf(
                        log.date, log.flow.orEmpty(), log.symptoms.replace('\u001f', ';'), log.moods.replace('\u001f', ';'),
                        log.energy?.toString().orEmpty(), log.discharge.orEmpty(), log.sex.toString(), log.protection.orEmpty(),
                        log.ovulationTest.orEmpty(), log.bbt?.toString().orEmpty(), log.weight?.toString().orEmpty(),
                        log.medication.orEmpty(), log.water?.toString().orEmpty(), log.sleep?.toString().orEmpty(), log.note.orEmpty(),
                    )
                },
            ))
            zip.putEntry("custom_symptoms.csv", csv(
                listOf(listOf("label", "created_at")) + snapshot.customSymptoms.map { listOf(it.label, it.createdAt.toString()) },
            ))
            zip.putEntry("import_history.csv", csv(
                listOf(listOf("source_name", "imported_at", "content_hash", "periods", "logs")) + snapshot.importRecords.map {
                    listOf(it.sourceName, it.importedAt.toString(), it.contentHash, it.periodsCount.toString(), it.logsCount.toString())
                },
            ))
            zip.putEntry("raw_import.json", gson.toJson(snapshot.rawImports))
        }
        return output.toByteArray()
    }

    private fun csv(rows: List<List<String>>): String = rows.joinToString("\r\n") { row -> row.joinToString(",") { value ->
        val escaped = value.replace("\"", "\"\"")
        if (escaped.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"$escaped\"" else escaped
    } } + "\r\n"

    private fun ZipOutputStream.putEntry(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }
}
