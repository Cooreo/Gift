package com.cooreo.gift.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class FloImporterTest {
    @Test
    fun importsNestedJsonZipAndKeepsSafeDiagnosticsValueFree() {
        val json = """
            {
              "export": {
                "periods": [
                  {"startDate":"2024-01-01","endDate":"2024-01-05","flow":"medium"},
                  {"startDate":"2024-01-29","endDate":"2024-02-02"}
                ],
                "dailyLogs": [
                  {"date":"2024-01-02","symptoms":["cramps","bloating"],"mood":"calm","note":"private note should not be copied","basalBodyTemperature":36.7,"weight":61.2,"sleepHours":7.5},
                  {"date":"2024-01-30","flow":"light","ovulationTest":"positive","medication":"vitamin"}
                ],
                "unknownPayload": {"secretField":"sensitive-value"}
              }
            }
        """.trimIndent()
        val archive = zipOf(
            "__MACOSX/._hidden.json" to "{\"period\":\"hidden\"}",
            ".hidden/skip.csv" to "date,period\n2024-01-01,true",
            "export/nested.json" to "\uFEFF$json",
            "notes/readme.txt" to "just a plain text export note",
        )
        val report = FloImporter.parse(archive, "flo-backup.zip", importedAt = 123L)

        assertTrue(report.recognized)
        assertEquals(123L, report.importedAt)
        assertEquals(2, report.periods.size)
        assertEquals(LocalDate.parse("2024-01-01"), report.periods.first().startDate)
        assertEquals(LocalDate.parse("2024-02-02"), report.periods.last().endDate)
        assertEquals(1, report.cycleCount)
        assertTrue(report.dayLogs.any { it.symptoms.containsAll(listOf("cramps", "bloating")) && it.note?.contains("private note") == true })
        assertTrue(report.dayLogs.any { it.bbtCelsius == 36.7 && it.weight == 61.2 && it.sleep == 7.5 })
        assertTrue(report.dayLogs.any { it.ovulationTest == "positive" && it.medication == "vitamin" })
        assertTrue(report.rawRecords.isNotEmpty())
        assertFalse(report.safeDebugInfo().contains("private note"))
        assertFalse(report.safeDebugInfo().contains("sensitive-value"))
        assertTrue(report.safeDebugInfo().contains("startDate"))
        assertFalse(report.files.any { it.name.contains("__MACOSX") || it.name.startsWith(".hidden") })
    }

    @Test
    fun importsCsvDailyPeriodRowsAndMergesNeighboringDays() {
        val csv = """date,period,flow,cramps,mood,notes,weight
2024-01-01,true,heavy,true,irritable,"quoted, note",60
2024-01-02,true,medium,false,calm,,60.4
2024-01-05,true,spotting,false,,,"""
        val archive = zipOf("cycle.csv" to "\uFEFF$csv")
        val report = FloImporter.parse(archive, "flo-csv.zip")

        assertTrue(report.recognized)
        assertEquals(1, report.periods.size)
        assertEquals(LocalDate.parse("2024-01-01"), report.periods.single().startDate)
        assertEquals(LocalDate.parse("2024-01-05"), report.periods.single().endDate)
        assertTrue(report.dayLogs.any { it.note == "quoted, note" })
        assertTrue(report.dayLogs.any { it.symptoms.contains("cramps") })
        assertEquals("heavy", report.dayLogs.first().flow)
    }

    @Test
    fun transposesNestedObjectsOfDateArrays() {
        val json = """{"records":{"periodHistory":{"startDate":["2024-03-01","2024-03-29"],"endDate":["2024-03-05","2024-04-02"]}}}"""
        val report = FloImporter.parse(zipOf("data.json" to json), "flo.zip")
        assertEquals(2, report.periods.size)
        assertEquals(LocalDate.parse("2024-03-29"), report.periods.last().startDate)
    }

    @Test
    fun nestedPeriodRowsKeepTheirPeriodContextWhenOnlyStartDatesArePresent() {
        val json = """{"data":{"periods":[{"startDate":"2024-03-01"},{"startDate":"2024-03-29"}]}}"""
        val report = FloImporter.parse(zipOf("export.json" to json), "flo.zip")
        assertEquals(2, report.periods.size)
        assertEquals(LocalDate.parse("2024-03-29"), report.periods.last().startDate)
    }

    @Test
    fun acceptsDotDateAndEpochSeconds() {
        assertEquals(LocalDate.parse("2024-02-03"), FloImporter.parseDate("03.02.2024"))
        assertEquals(LocalDate.parse("2024-01-01"), FloImporter.parseDate("1704067200"))
        assertEquals(LocalDate.parse("2024-01-01"), FloImporter.parseDate("1704067200000"))
        assertEquals(null, FloImporter.parseDate("31.02.2024"))
        assertEquals(LocalDate.parse("2024-02-03"), FloImporter.parseDate("03/02/2024", Locale.forLanguageTag("pl-PL")))
        assertEquals(LocalDate.parse("2024-03-02"), FloImporter.parseDate("03/02/2024", Locale.US))
    }

    @Test
    fun ignoresFutureCyclePredictionsFromAnArchive() {
        val future = LocalDate.now().plusDays(3)
        val json = """{"periods":[{"startDate":"$future","endDate":"${future.plusDays(4)}"}],"dailyLogs":[{"date":"$future","note":"future"}]}"""
        val report = FloImporter.parse(zipOf("export.json" to json), "flo.zip")
        assertTrue(report.periods.isEmpty())
        assertTrue(report.dayLogs.isEmpty())
        assertFalse(report.recognized)
        assertTrue(report.skippedReasons.any { it.contains("future-dated") })
    }

    @Test
    fun repeatedArchiveProducesStableHashAndNoRecognizerWhenUnknown() {
        val archive = zipOf("unknown.csv" to "animal,color\nmoon,blue")
        val first = FloImporter.parse(archive, "unknown.zip")
        val second = FloImporter.parse(archive, "unknown.zip")
        assertEquals(first.contentHash, second.contentHash)
        assertFalse(first.recognized)
        assertFalse(first.safeDebugInfo().contains("moon"))
    }

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
