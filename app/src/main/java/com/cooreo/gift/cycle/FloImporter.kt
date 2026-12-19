package com.cooreo.gift.cycle

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlin.math.abs

data class ImportedPeriod(val startDate: LocalDate, val endDate: LocalDate)

data class ImportedDayLog(
    val date: LocalDate,
    val flow: String? = null,
    val symptoms: List<String> = emptyList(),
    val moods: List<String> = emptyList(),
    val energy: Int? = null,
    val discharge: String? = null,
    val sex: Boolean = false,
    val protection: String? = null,
    val ovulationTest: String? = null,
    val bbtCelsius: Double? = null,
    val weight: Double? = null,
    val medication: String? = null,
    val water: Int? = null,
    val sleep: Double? = null,
    val note: String? = null,
)

data class ImportedRawRecord(
    val entryName: String,
    val recordIndex: Int,
    val fieldNames: List<String>,
    val payload: String,
)

data class FloFileDebugInfo(val name: String, val firstKeys: List<String>)

data class FloImportReport(
    val sourceName: String,
    val importedAt: Long,
    val contentHash: String,
    val periods: List<ImportedPeriod>,
    val dayLogs: List<ImportedDayLog>,
    val cycleCount: Int,
    val noteCount: Int,
    val rawRecords: List<ImportedRawRecord>,
    val files: List<FloFileDebugInfo>,
    val skippedReasons: List<String>,
) {
    val recognized: Boolean get() = periods.isNotEmpty() || dayLogs.isNotEmpty()
    val symptomLogCount: Int get() = dayLogs.count { it.symptoms.isNotEmpty() }
    val dateRange: Pair<LocalDate, LocalDate>? get() {
        val dates = periods.flatMap { listOf(it.startDate, it.endDate) } + dayLogs.map { it.date }
        return dates.minOrNull()?.let { first -> dates.maxOrNull()?.let { last -> first to last } }
    }

    /** Safe to copy or attach to a bug report: file types and field labels only, never names or values. */
    fun safeDebugInfo(): String = buildString {
        appendLine("Archive structure (field names only; no health-data values)")
        if (files.isEmpty()) appendLine("No readable entries")
        files.take(50).forEachIndexed { index, file ->
            val extension = file.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                .filter(Char::isLetter).take(8).takeIf(String::isNotBlank)
            append("Entry ${index + 1}")
            extension?.let { append(" (.$it)") }
            append(" — fields: ")
            appendLine(file.firstKeys.take(3).mapNotNull(::safeFieldLabel).joinToString(", ").ifBlank { "(none detected)" })
        }
        if (files.size > 50) appendLine("Additional entries omitted")
        if (skippedReasons.isNotEmpty()) appendLine("Skipped records: ${skippedReasons.size}")
    }.trim()

    private fun safeFieldLabel(value: String): String? {
        if (value.startsWith("__gift_", ignoreCase = true)) return null
        val label = value.filter { it.isLetter() || it == '_' || it == '-' || it == '.' || it.isWhitespace() }
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(40)
        return label.takeIf { it.any(Char::isLetter) }
    }
}

/** Tolerant, local-only reader for ZIP exports with unknown schemas. */
object FloImporter {
    private const val MAX_ARCHIVE_BYTES = 80 * 1024 * 1024
    private const val MAX_ENTRY_BYTES = 20 * 1024 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 60 * 1024 * 1024
    private const val MAX_ARCHIVE_ENTRIES = 500
    private const val MAX_RECORDS_PER_FILE = 20_000
    private const val MAX_RECORDS_PER_ARCHIVE = 20_000
    private const val PERIOD_CONTEXT_KEY = "__gift_period_context"
    private val gson = Gson()

    fun parse(zipBytes: ByteArray, sourceName: String, importedAt: Long = System.currentTimeMillis()): FloImportReport {
        require(zipBytes.size <= MAX_ARCHIVE_BYTES) { "The archive is larger than 80 MB." }
        val contentHash = sha256(zipBytes)
        val rawRecords = mutableListOf<ImportedRawRecord>()
        val debugFiles = mutableListOf<FloFileDebugInfo>()
        val skipped = mutableListOf<String>()
        val records = mutableListOf<Pair<String, Map<String, String>>>()
        var uncompressedBytes = 0L
        var entryCount = 0
        var recordCount = 0
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryCount++
                require(entryCount <= MAX_ARCHIVE_ENTRIES) { "The archive contains too many entries." }
                val normalized = entry.name.replace('\\', '/')
                val lower = normalized.lowercase(Locale.ROOT)
                val bytes = readEntryBounded(zip, MAX_ENTRY_BYTES)
                uncompressedBytes += bytes.size
                require(uncompressedBytes <= MAX_TOTAL_UNCOMPRESSED_BYTES) { "The archive expands to more than 60 MB." }
                val ignored = entry.isDirectory || normalized.split('/').any { part ->
                    part.isBlank() || part.startsWith('.') || part.equals("__MACOSX", ignoreCase = true)
                }
                if (ignored) {
                    zip.closeEntry()
                    continue
                }
                val supported = lower.endsWith(".json") || lower.endsWith(".csv") || lower.endsWith(".txt")
                if (!supported) {
                    debugFiles += FloFileDebugInfo(normalized, emptyList())
                    zip.closeEntry()
                    continue
                }
                val text = String(bytes, StandardCharsets.UTF_8).removePrefix("\uFEFF").trimStart('\uFEFF', '\u0000', ' ', '\n', '\r', '\t')
                val parsed = try {
                    when {
                        lower.endsWith(".csv") -> parseCsv(text)
                        lower.endsWith(".json") -> parseJson(text)
                        lower.endsWith(".txt") && (text.startsWith('{') || text.startsWith('[')) -> parseJson(text)
                        else -> emptyList()
                    }
                } catch (_: Exception) {
                    skipped += "$normalized: could not parse this file format."
                    emptyList()
                }
                val keys = parsed.firstOrNull()?.keys?.filterNot { it == PERIOD_CONTEXT_KEY }?.take(3).orEmpty()
                debugFiles += FloFileDebugInfo(normalized, keys)
                if (parsed.isEmpty() && text.isNotBlank()) skipped += "$normalized: no rows or JSON records were found."
                require(parsed.size <= MAX_RECORDS_PER_FILE) { "A file contains too many records." }
                require(recordCount + parsed.size <= MAX_RECORDS_PER_ARCHIVE) { "The archive contains too many records." }
                recordCount += parsed.size
                parsed.forEachIndexed { index, record ->
                    records += normalized to record
                    val rawRecord = record.filterKeys { it != PERIOD_CONTEXT_KEY }
                    rawRecords += ImportedRawRecord(
                        entryName = normalized,
                        recordIndex = index,
                        fieldNames = rawRecord.keys.toList(),
                        payload = gson.toJson(rawRecord),
                    )
                }
                zip.closeEntry()
            }
        }

        val explicitPeriods = mutableListOf<ImportedPeriod>()
        val periodDays = mutableSetOf<LocalDate>()
        val logValues = linkedMapOf<LocalDate, MutableLog>()
        val today = LocalDate.now()
        records.forEachIndexed { index, (fileName, record) ->
            val parsedDates = record.entries.mapNotNull { (key, value) ->
                parseDate(value)?.let { ParsedFieldDate(key, it) }
            }
            val start = parsedDates.firstOrNull { date ->
                val key = normalize(date.key)
                key.contains("start") || key.contains("begin") || key.contains("from")
            }?.date
            val end = parsedDates.firstOrNull { date ->
                val key = normalize(date.key)
                key.contains("end") || key.contains("finish") || key.contains("until")
            }?.date
            val fileContext = normalize(fileName).let { it.contains("period") || it.contains("menstru") }
            val periodContext = fileContext || record.keys.any { key ->
                val normalized = normalize(key)
                key == PERIOD_CONTEXT_KEY || normalized.contains("period") || normalized.contains("menstru") ||
                    normalized.contains("bleed") || normalized.contains("cycle")
            }
            val dateField = parsedDates.firstOrNull { date ->
                val key = normalize(date.key)
                key.contains("date") || key.contains("day") || key in setOf("when", "loggedat", "timestamp")
            }
            val primaryDate = dateField?.date ?: start ?: parsedDates.firstOrNull()?.date
            if (start?.isAfter(today) == true || primaryDate?.isAfter(today) == true) {
                skipped += "$fileName: record ${index + 1} contains future-dated data and was not imported."
                return@forEachIndexed
            }
            val flowEntry = record.entries.firstOrNull { normalize(it.key).contains("flow") || normalize(it.key).contains("bleed") }
            val hasFlow = flowEntry?.value?.let { !isFalsy(it) } == true
            val periodFlag = record.entries.firstOrNull { normalize(it.key) in setOf("period", "isperiod", "menstruating", "bleeding") }
            val hasPeriodFlag = periodFlag?.value?.let(::isTruthy) == true
            if (start != null && end != null) {
                if (!end.isBefore(start)) explicitPeriods += ImportedPeriod(start, minOf(end, today))
                else skipped += "$fileName: record ${index + 1} had an end before its start."
            } else if (start != null && periodContext) {
                periodDays += start
            } else if (primaryDate != null && (periodContext || hasPeriodFlag || hasFlow)) {
                if (hasFlow || hasPeriodFlag || periodContext) periodDays += primaryDate
            }

            if (primaryDate != null) {
                val mutable = logValues.getOrPut(primaryDate) { MutableLog(primaryDate) }
                applyLogFields(mutable, record)
            } else if (record.keys.none { normalize(it).contains("period") || normalize(it).contains("cycle") }) {
                skipped += "$fileName: record ${index + 1} had no parseable date."
            }
        }

        val mergedPeriods = mergePeriods(explicitPeriods + consecutiveRanges(periodDays))
        val logs = logValues.values
            .map { it.toImported() }
            .filter { log -> log.hasUsefulData() }
            .sortedBy { it.date }
        val cycles = mergedPeriods.zipWithNext { previous, next ->
            ChronoDays.between(previous.startDate, next.startDate)
        }.count { it > 0 }
        return FloImportReport(
            sourceName = sourceName,
            importedAt = importedAt,
            contentHash = contentHash,
            periods = mergedPeriods,
            dayLogs = logs,
            cycleCount = cycles,
            noteCount = logs.count { !it.note.isNullOrBlank() },
            rawRecords = rawRecords,
            files = debugFiles,
            skippedReasons = skipped.distinct().take(100),
        )
    }

    fun parseDate(value: String, locale: Locale = Locale.getDefault()): LocalDate? {
        val trimmed = value.trim().trim('"', '\'', ' ', '\u0000')
        if (trimmed.isEmpty()) return null
        val number = trimmed.toLongOrNull()
        if (number != null && abs(number) >= 100_000_000L) {
            return try {
                val millis = if (abs(number) < 100_000_000_000L) number * 1000L else number
                Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate().takeIf(::isReasonableImportDate)
            } catch (_: Exception) {
                null
            }
        }
        val candidates = listOf(
            trimmed,
            trimmed.take(10),
            trimmed.substringBefore(' '),
        ).distinct()
        val isoDate = DateTimeFormatter.ISO_LOCAL_DATE
        for (candidate in candidates) {
            try { return LocalDate.parse(candidate, isoDate).takeIf(::isReasonableImportDate) } catch (_: DateTimeParseException) { }
            val slashPatterns = if (locale.country.equals("US", ignoreCase = true)) {
                listOf("M/d/uuuu", "MM/dd/uuuu", "d/M/uuuu", "dd/MM/uuuu")
            } else {
                listOf("d/M/uuuu", "dd/MM/uuuu", "M/d/uuuu", "MM/dd/uuuu")
            }
            for (pattern in listOf("d.M.uuuu", "dd.MM.uuuu") + slashPatterns + listOf("uuuu/M/d", "uuuu/MM/dd")) {
                try {
                    val formatter = DateTimeFormatter.ofPattern(pattern, Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
                    return LocalDate.parse(candidate, formatter).takeIf(::isReasonableImportDate)
                } catch (_: DateTimeParseException) { }
            }
            try { return OffsetDateTime.parse(candidate).toLocalDate().takeIf(::isReasonableImportDate) } catch (_: DateTimeParseException) { }
            try { return LocalDateTime.parse(candidate).toLocalDate().takeIf(::isReasonableImportDate) } catch (_: DateTimeParseException) { }
            try { return Instant.parse(candidate).atZone(java.time.ZoneOffset.UTC).toLocalDate().takeIf(::isReasonableImportDate) } catch (_: DateTimeParseException) { }
        }
        return null
    }

    private fun isReasonableImportDate(date: LocalDate): Boolean =
        date.year >= 1900 && date.year <= LocalDate.now().year + 5

    private fun readEntryBounded(zip: ZipInputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = zip.read(buffer)
            if (count < 0) break
            if (output.size() + count > limit) throw IllegalArgumentException("An archive entry is larger than 20 MB.")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun parseJson(text: String): List<Map<String, String>> {
        if (text.isBlank()) return emptyList()
        val root = JsonParser.parseString(text)
        val result = mutableListOf<Map<String, String>>()
        collectJson(root, emptyMap(), result)
        return result
    }

    private fun collectJson(element: JsonElement, inherited: Map<String, String>, result: MutableList<Map<String, String>>) {
        when {
            element.isJsonArray -> element.asJsonArray.forEach { child -> collectJson(child, inherited, result) }
            element.isJsonObject -> {
                val obj = element.asJsonObject
                val fields = LinkedHashMap(inherited)
                val primitiveArrays = linkedMapOf<String, List<String>>()
                val objectChildren = mutableListOf<Pair<JsonObject, Map<String, String>>>()
                obj.entrySet().forEach { (key, value) ->
                    when {
                        value.isJsonPrimitive || value.isJsonNull -> putField(fields, key, scalarString(value))
                        value.isJsonObject -> {
                            flattenScalars(value.asJsonObject, key, fields)
                            if (containsRecordArrays(value.asJsonObject)) {
                                val childFields = inheritedForChild(fields, obj, key)
                                objectChildren += value.asJsonObject to childFields
                            }
                        }
                        value.isJsonArray -> {
                            val array = value.asJsonArray
                            if (array.all { it.isJsonPrimitive || it.isJsonNull }) {
                                primitiveArrays[key] = array.map(::scalarString)
                            } else {
                                val childFields = inheritedForChild(fields, obj, key)
                                array.forEach { child ->
                                    when {
                                        child.isJsonObject -> objectChildren += child.asJsonObject to childFields
                                        child.isJsonArray -> collectJson(child, childFields, result)
                                    }
                                }
                            }
                        }
                    }
                    if (objectChildren.size > MAX_RECORDS_PER_FILE) throw IllegalArgumentException("A file contains too many records.")
                }
                val dateArrays = primitiveArrays.keys.any(::isDateArrayKey)
                if (dateArrays && primitiveArrays.values.any { it.size > 1 }) {
                    val rowCount = primitiveArrays.values.maxOfOrNull { it.size } ?: 0
                    repeat(rowCount) { rowIndex ->
                        val row = LinkedHashMap(fields)
                        primitiveArrays.forEach { (key, values) ->
                            values.getOrNull(rowIndex)?.let { putField(row, key, it) }
                        }
                        if (row.isNotEmpty()) appendJsonRecord(result, row)
                    }
                } else {
                    primitiveArrays.forEach { (key, values) -> putField(fields, key, values.filter(String::isNotBlank).joinToString(", ")) }
                    if (objectChildren.isEmpty() || fieldsHasRecordSignal(fields)) {
                        if (fields.isNotEmpty()) appendJsonRecord(result, fields)
                    }
                }
                objectChildren.forEach { (child, childFields) -> collectJson(child, childFields, result) }
            }
            element.isJsonPrimitive -> {
                if (!element.asJsonPrimitive.isString && !element.asJsonPrimitive.isNumber && !element.asJsonPrimitive.isBoolean) return
                appendJsonRecord(result, inherited + ("value" to scalarString(element)))
            }
        }
    }

    private fun appendJsonRecord(result: MutableList<Map<String, String>>, record: Map<String, String>) {
        if (result.size >= MAX_RECORDS_PER_FILE) throw IllegalArgumentException("A file contains too many records.")
        result += record
    }

    private fun inheritedForChild(
        fields: Map<String, String>,
        parent: JsonObject,
        childKey: String,
    ): Map<String, String> {
        val inheritedFields = fields.filterKeys { key -> !isStructuredObjectValue(parent, key) }
        val normalized = normalize(childKey)
        return if (normalized.contains("period") || normalized.contains("menstru") || normalized.contains("cycle")) {
            inheritedFields + (PERIOD_CONTEXT_KEY to "true")
        } else inheritedFields
    }

    private fun containsRecordArrays(obj: JsonObject): Boolean = obj.entrySet().any { (key, value) ->
        when {
            value.isJsonArray -> value.asJsonArray.any { it.isJsonObject } ||
                (isDateArrayKey(key) && value.asJsonArray.size() > 1)
            value.isJsonObject -> containsRecordArrays(value.asJsonObject)
            else -> false
        }
    }

    private fun isDateArrayKey(key: String): Boolean {
        val normalized = normalize(key)
        return normalized.contains("date") || normalized.contains("start") || normalized.contains("period") || normalized.contains("menstru") || normalized == "days"
    }

    private fun isStructuredObjectValue(obj: JsonObject, fieldName: String): Boolean =
        obj.get(fieldName)?.isJsonArray == true || obj.get(fieldName)?.isJsonObject == true

    private fun fieldsHasRecordSignal(fields: Map<String, String>): Boolean = fields.keys.any { key ->
        val normalized = normalize(key)
        normalized.contains("date") || normalized.contains("start") || normalized.contains("period") || normalized.contains("menstru")
    }

    private fun flattenScalars(obj: JsonObject, prefix: String, result: MutableMap<String, String>) {
        obj.entrySet().forEach { (key, value) ->
            val full = "$prefix.$key"
            when {
                value.isJsonPrimitive || value.isJsonNull -> putField(result, full, scalarString(value))
                value.isJsonObject -> flattenScalars(value.asJsonObject, full, result)
                value.isJsonArray && value.asJsonArray.all { it.isJsonPrimitive || it.isJsonNull } -> {
                    val values = value.asJsonArray.map(::scalarString).filter(String::isNotBlank)
                    if (!isDateArrayKey(key) || values.size <= 1) putField(result, full, values.joinToString(", "))
                }
            }
        }
    }

    private fun putField(fields: MutableMap<String, String>, key: String, value: String) {
        fields[key] = value
        val leaf = key.substringAfterLast('.')
        fields.putIfAbsent(leaf, value)
    }

    private fun scalarString(element: JsonElement): String = when {
        element.isJsonNull -> ""
        element.isJsonPrimitive -> element.asJsonPrimitive.asString
        else -> element.toString()
    }

    private fun parseCsv(text: String): List<Map<String, String>> {
        val sourceLines = text.removePrefix("\uFEFF").trim()
        if (sourceLines.isEmpty()) return emptyList()
        val delimiter = listOf(',', ';', '\t').maxByOrNull { candidate -> sourceLines.lineSequence().firstOrNull().orEmpty().count { it == candidate } } ?: ','
        val rows = parseCsvRows(sourceLines, delimiter).filter { row -> row.any(String::isNotBlank) }
        if (rows.isEmpty()) return emptyList()
        val headers = rows.first().mapIndexed { index, header -> header.trim().ifBlank { "column_${index + 1}" } }
        if (rows.size == 1) return listOf(headers.associateWith { "" })
        return rows.drop(1).map { row ->
            linkedMapOf<String, String>().apply {
                headers.forEachIndexed { index, header -> put(header, row.getOrElse(index) { "" }.trim()) }
            }
        }
    }

    private fun parseCsvRows(text: String, delimiter: Char): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var index = 0
        while (index < text.length) {
            val character = text[index]
            when {
                character == '"' && quoted && index + 1 < text.length && text[index + 1] == '"' -> {
                    field.append('"'); index++
                }
                character == '"' -> quoted = !quoted
                character == delimiter && !quoted -> {
                    row += field.toString(); field.clear()
                }
                (character == '\n' || character == '\r') && !quoted -> {
                    row += field.toString(); field.clear()
                    if (rows.size >= MAX_RECORDS_PER_FILE + 1) throw IllegalArgumentException("A file contains too many records.")
                    rows += row; row = mutableListOf()
                    if (character == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
                }
                else -> field.append(character)
            }
            index++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row += field.toString()
            if (rows.size >= MAX_RECORDS_PER_FILE + 1) throw IllegalArgumentException("A file contains too many records.")
            rows += row
        }
        return rows
    }

    private fun applyLogFields(log: MutableLog, fields: Map<String, String>) {
        fields.forEach { (key, rawValue) ->
            val value = rawValue.trim()
            if (value.isEmpty() || isFalsy(value)) return@forEach
            val normalized = normalize(key)
            when {
                normalized.contains("symptom") || normalized in KNOWN_SYMPTOMS -> {
                    val items = if (normalized in KNOWN_SYMPTOMS) listOf(key.substringAfterLast('.')) else splitList(value)
                    log.symptoms += items.filter { it.isNotBlank() }
                }
                normalized.contains("mood") || normalized.contains("emotion") -> log.moods += splitList(value)
                normalized.contains("flow") || normalized.contains("bleed") -> log.flow = normalizeFlow(value)
                normalized.contains("energy") -> log.energy = value.toIntOrNull()?.coerceIn(0, 5)
                normalized.contains("discharge") || normalized.contains("cervicalmucus") -> log.discharge = value
                normalized.contains("ovulationtest") || normalized.contains("lhresult") || normalized == "lh" -> log.ovulationTest = value
                normalized.contains("bbt") || normalized.contains("basaltemperature") || normalized.contains("temperature") || normalized == "temp" -> {
                    parseNumber(value)?.let { number -> log.bbtCelsius = if (number in 90.0..110.0) (number - 32.0) * 5.0 / 9.0 else number }
                }
                normalized.contains("weight") -> log.weight = parseNumber(value)
                normalized.contains("sex") || normalized.contains("intercourse") -> log.sex = isTruthy(value)
                normalized.contains("protection") || normalized.contains("contracept") -> log.protection = value
                normalized.contains("medication") || normalized.contains("pill") || normalized.contains("drug") -> log.medication = value
                normalized.contains("water") || normalized.contains("hydration") -> log.water = parseNumber(value)?.toInt()
                normalized.contains("sleep") -> log.sleep = parseNumber(value)
                normalized.contains("note") || normalized.contains("journal") || normalized.contains("comment") -> log.notes += value
            }
        }
    }

    private fun normalizeFlow(value: String): String {
        val text = value.lowercase(Locale.ROOT)
        return when {
            text.contains("spot") -> "spotting"
            text.contains("heavy") || text.contains("high") -> "heavy"
            text.contains("medium") || text.contains("moderate") -> "medium"
            text.contains("light") || text.contains("low") -> "light"
            else -> value
        }
    }

    private fun parseNumber(value: String): Double? = value.trim().replace(',', '.').replace(Regex("[^0-9.+\\-]"), "").toDoubleOrNull()
    private fun splitList(value: String): List<String> = value.split(',', ';', '|').map(String::trim).filter(String::isNotBlank).distinct()
    private fun normalize(value: String): String = value.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")
    private fun isTruthy(value: String): Boolean = value.trim().lowercase(Locale.ROOT) in setOf("true", "yes", "1", "y", "period", "positive")
    private fun isFalsy(value: String): Boolean = value.trim().lowercase(Locale.ROOT) in setOf("false", "no", "0", "n", "none", "null", "no flow", "")
    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun mergePeriods(periods: List<ImportedPeriod>): List<ImportedPeriod> {
        val sorted = periods.map { period ->
            if (period.endDate.isBefore(period.startDate)) ImportedPeriod(period.endDate, period.startDate) else period
        }.distinct().sortedBy { it.startDate }
        val merged = mutableListOf<ImportedPeriod>()
        sorted.forEach { next ->
            val previous = merged.lastOrNull()
            if (previous != null && ChronoDays.between(previous.endDate, next.startDate) <= 3) {
                merged[merged.lastIndex] = ImportedPeriod(previous.startDate, maxOf(previous.endDate, next.endDate))
            } else merged += next
        }
        return merged
    }

    private fun consecutiveRanges(days: Set<LocalDate>): List<ImportedPeriod> {
        if (days.isEmpty()) return emptyList()
        val sorted = days.sorted()
        val ranges = mutableListOf<ImportedPeriod>()
        var start = sorted.first()
        var end = start
        sorted.drop(1).forEach { date ->
            if (ChronoDays.between(end, date) <= 3) end = date
            else {
                ranges += ImportedPeriod(start, end)
                start = date
                end = date
            }
        }
        ranges += ImportedPeriod(start, end)
        return ranges
    }

    private data class ParsedFieldDate(val key: String, val date: LocalDate)

    private class MutableLog(val date: LocalDate) {
        var flow: String? = null
        val symptoms = mutableListOf<String>()
        val moods = mutableListOf<String>()
        var energy: Int? = null
        var discharge: String? = null
        var sex = false
        var protection: String? = null
        var ovulationTest: String? = null
        var bbtCelsius: Double? = null
        var weight: Double? = null
        var medication: String? = null
        var water: Int? = null
        var sleep: Double? = null
        val notes = mutableListOf<String>()

        fun toImported() = ImportedDayLog(
            date = date,
            flow = flow,
            symptoms = symptoms.distinct(),
            moods = moods.distinct(),
            energy = energy,
            discharge = discharge,
            sex = sex,
            protection = protection,
            ovulationTest = ovulationTest,
            bbtCelsius = bbtCelsius,
            weight = weight,
            medication = medication,
            water = water,
            sleep = sleep,
            note = notes.distinct().joinToString("\n").ifBlank { null },
        )
    }

    private fun ImportedDayLog.hasUsefulData(): Boolean =
        flow != null || symptoms.isNotEmpty() || moods.isNotEmpty() || energy != null || discharge != null || sex ||
            protection != null || ovulationTest != null || bbtCelsius != null || weight != null || medication != null ||
            water != null || sleep != null || !note.isNullOrBlank()

    private val KNOWN_SYMPTOMS = setOf(
        "cramps", "headache", "bloating", "backpain", "breasttenderness", "acne", "nausea", "fatigue",
        "insomnia", "cravings", "tenderbreasts", "migraine", "constipation", "diarrhea", "dizziness",
    )

    private object ChronoDays {
        fun between(first: LocalDate, second: LocalDate): Long = java.time.temporal.ChronoUnit.DAYS.between(first, second)
    }
}
