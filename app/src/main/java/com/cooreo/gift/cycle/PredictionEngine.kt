package com.cooreo.gift.cycle

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.sqrt
import kotlin.math.roundToInt

/** Input types intentionally have no Android or persistence dependency so the engine is JVM-testable. */
data class CyclePeriod(val startDate: LocalDate, val endDate: LocalDate? = null)
data class CycleDayLog(
    val date: LocalDate,
    val ovulationTest: String? = null,
    val bbtCelsius: Double? = null,
)

enum class CyclePhase {
    MENSTRUAL,
    FOLLICULAR,
    FERTILE_WINDOW,
    OVULATION,
    LUTEAL_EARLY,
    LUTEAL_LATE,
    PMS,
    UNKNOWN,
}

enum class PredictionConfidence { LOW, MEDIUM, HIGH }

data class CycleLengthSample(
    val from: LocalDate,
    val to: LocalDate,
    val days: Int,
    val isOutlier: Boolean,
)

data class PredictedCycle(
    val startDate: LocalDate,
    val periodEndDate: LocalDate,
    val fertileStart: LocalDate,
    val fertileEnd: LocalDate,
    val peakStart: LocalDate,
    val ovulationDate: LocalDate,
    val pmsStart: LocalDate,
    val confidence: PredictionConfidence,
    val dateToleranceDays: Int,
)

data class CyclePrediction(
    val hasData: Boolean,
    val asOfDate: LocalDate,
    val cycleLength: Int,
    val periodLength: Int,
    val averageCycleLength: Double?,
    val standardDeviation: Double?,
    val dateToleranceDays: Int,
    val confidence: PredictionConfidence,
    val samples: List<CycleLengthSample>,
    val outliers: List<CycleLengthSample>,
    val currentCycleDay: Int?,
    val currentPhase: CyclePhase,
    val nextPeriodDate: LocalDate?,
    val daysUntilNextPeriod: Long?,
    val daysLate: Long,
    val currentOvulationDate: LocalDate?,
    val currentFertileStart: LocalDate?,
    val currentFertileEnd: LocalDate?,
    val currentPeakStart: LocalDate?,
    val currentPmsStart: LocalDate?,
    val predictedCycles: List<PredictedCycle>,
    val irregularityWarning: Boolean,
    val referencePeriodStart: LocalDate?,
    val lutealDays: Int,
    val actualPeriods: List<CyclePeriod>,
) {
    fun phaseFor(date: LocalDate): CyclePhase {
        if (!hasData) return CyclePhase.UNKNOWN
        val actual = actualPeriods.firstOrNull { period ->
            val end = period.endDate ?: if (period.startDate.isAfter(asOfDate)) period.startDate else asOfDate
            date >= period.startDate && date <= end
        }
        if (actual != null) return CyclePhase.MENSTRUAL
        val anchor = referencePeriodStart ?: return CyclePhase.UNKNOWN
        val projected = predictedCycles.firstOrNull {
            it.startDate.isAfter(asOfDate) && date >= it.startDate && date < it.startDate.plusDays(cycleLength.toLong())
        }
        val knownStart = actualPeriods.lastOrNull { !it.startDate.isAfter(date) }?.startDate
        val cycleStart = projected?.startDate ?: knownStart ?: run {
            val difference = ChronoUnit.DAYS.between(anchor, date).toInt()
            val cycleIndex = Math.floorDiv(difference, cycleLength)
            anchor.plusDays(cycleIndex.toLong() * cycleLength)
        }
        val isCurrentCycle = cycleStart == anchor
        val nextKnownStart = actualPeriods.firstOrNull { it.startDate.isAfter(cycleStart) }?.startDate
        val cycleEnd = projected?.startDate?.plusDays(cycleLength.toLong()) ?: nextKnownStart ?: cycleStart.plusDays(cycleLength.toLong())
        val ovulation = projected?.ovulationDate ?: (if (isCurrentCycle) currentOvulationDate else cycleEnd.minusDays(lutealDays.toLong()))
            ?: return CyclePhase.UNKNOWN
        val periodEnd = projected?.periodEndDate ?: actualPeriods.firstOrNull { it.startDate == cycleStart }?.endDate
            ?: cycleStart.plusDays((periodLength - 1).toLong())
        if (date >= cycleStart && date <= periodEnd) return CyclePhase.MENSTRUAL
        if (date == ovulation) return CyclePhase.OVULATION
        if (date in ovulation.minusDays(5)..ovulation.plusDays(1)) return CyclePhase.FERTILE_WINDOW
        if (date >= cycleEnd.minusDays(5) && date < cycleEnd) return CyclePhase.PMS
        if (date > ovulation) {
            return if (ChronoUnit.DAYS.between(ovulation, date) <= 7) CyclePhase.LUTEAL_EARLY else CyclePhase.LUTEAL_LATE
        }
        return CyclePhase.FOLLICULAR
    }
}

object PredictionEngine {
    private const val MIN_CYCLE_DAYS = 15
    private const val MAX_CYCLE_DAYS = 90
    private const val RECENT_CYCLES = 6
    private const val FUTURE_CYCLES = 6

    fun predict(
        periods: List<CyclePeriod>,
        logs: List<CycleDayLog> = emptyList(),
        today: LocalDate = LocalDate.now(),
        lutealDays: Int = 14,
        cycleLengthOverride: Int = 0,
        periodLengthOverride: Int = 0,
    ): CyclePrediction {
        val ordered = periods.distinctBy { it.startDate }.sortedBy { it.startDate }
        val allSamples = ordered.zipWithNext { previous, next ->
            val length = ChronoUnit.DAYS.between(previous.startDate, next.startDate).toInt()
            CycleLengthSample(previous.startDate, next.startDate, length, length !in MIN_CYCLE_DAYS..MAX_CYCLE_DAYS)
        }
        val validRecent = allSamples.filterNot { it.isOutlier }.takeLast(RECENT_CYCLES)
        val outliers = allSamples.filter { it.isOutlier }
        val weights = validRecent.indices.map { it + 1 }
        val weightedAverage = if (validRecent.isNotEmpty()) {
            validRecent.indices.sumOf { validRecent[it].days.toDouble() * weights[it] } / weights.sum().toDouble()
        } else null
        val calculatedLength = weightedAverage?.let { it.roundToInt().coerceIn(MIN_CYCLE_DAYS, MAX_CYCLE_DAYS) } ?: 28
        val cycleLength = if (cycleLengthOverride in MIN_CYCLE_DAYS..MAX_CYCLE_DAYS) cycleLengthOverride else calculatedLength
        val deviations = validRecent.map { it.days.toDouble() }
        val standardDeviation = if (deviations.size > 1) {
            val mean = deviations.average()
            sqrt(deviations.sumOf { (it - mean) * (it - mean) } / deviations.size)
        } else null
        val tolerance = standardDeviation?.let { ceil(it).toInt().coerceAtLeast(1) } ?: 0
        val confidence = when {
            validRecent.size >= 5 && (standardDeviation ?: 99.0) <= 3.0 -> PredictionConfidence.HIGH
            validRecent.size >= 3 && (standardDeviation ?: 99.0) <= 7.0 -> PredictionConfidence.MEDIUM
            else -> PredictionConfidence.LOW
        }

        val periodLengths = ordered.mapNotNull { period ->
            period.endDate?.takeIf { !it.isBefore(period.startDate) }
                ?.let { ChronoUnit.DAYS.between(period.startDate, it).toInt() + 1 }
                ?.takeIf { it in 1..15 }
        }.takeLast(RECENT_CYCLES)
        val averagePeriod = periodLengths.takeIf { it.isNotEmpty() }?.average()?.let { it.roundToInt().coerceAtLeast(1) } ?: 5
        val periodLength = if (periodLengthOverride in 1..15) periodLengthOverride else averagePeriod
        val hasData = ordered.isNotEmpty()
        if (!hasData) {
            return CyclePrediction(
                hasData = false,
                asOfDate = today,
                cycleLength = cycleLength,
                periodLength = periodLength,
                averageCycleLength = weightedAverage,
                standardDeviation = standardDeviation,
                dateToleranceDays = tolerance,
                confidence = confidence,
                samples = allSamples,
                outliers = outliers,
                currentCycleDay = null,
                currentPhase = CyclePhase.UNKNOWN,
                nextPeriodDate = null,
                daysUntilNextPeriod = null,
                daysLate = 0,
                currentOvulationDate = null,
                currentFertileStart = null,
                currentFertileEnd = null,
                currentPeakStart = null,
                currentPmsStart = null,
                predictedCycles = emptyList(),
                irregularityWarning = false,
                referencePeriodStart = null,
                lutealDays = lutealDays.coerceIn(8, 20),
                actualPeriods = emptyList(),
            )
        }

        val anchor = ordered.lastOrNull { !it.startDate.isAfter(today) } ?: ordered.first()
        val cycleDay = if (anchor.startDate <= today) ChronoUnit.DAYS.between(anchor.startDate, today).toInt() + 1 else 1
        val nextPeriod = anchor.startDate.plusDays(cycleLength.toLong())
        val luteal = lutealDays.coerceIn(8, 20)
        val logsInCurrentCycle = logs.filter { !it.date.isBefore(anchor.startDate) && !it.date.isAfter(today) }.sortedBy { it.date }
        val detectedOvulation = detectOvulationFromLogs(logsInCurrentCycle)
        val nominalOvulation = nextPeriod.minusDays(luteal.toLong())
        val correctedRangeEnd = today.plusDays(2)
        val currentOvulation = detectedOvulation?.takeIf { it >= anchor.startDate && it <= correctedRangeEnd } ?: nominalOvulation
        val currentFertileStart = currentOvulation.minusDays(5)
        val currentFertileEnd = currentOvulation.plusDays(1)
        val currentPeakStart = currentOvulation.minusDays(2)
        val currentPmsStart = nextPeriod.minusDays(5)
        val future = (0 until FUTURE_CYCLES).map { index ->
            val start = nextPeriod.plusDays(cycleLength.toLong() * index)
            val ovulation = start.plusDays((cycleLength - luteal).toLong())
            PredictedCycle(
                startDate = start,
                periodEndDate = start.plusDays(periodLength.toLong() - 1),
                fertileStart = ovulation.minusDays(5),
                fertileEnd = ovulation.plusDays(1),
                peakStart = ovulation.minusDays(2),
                ovulationDate = ovulation,
                pmsStart = start.minusDays(5),
                confidence = confidence,
                dateToleranceDays = tolerance,
            )
        }
        val currentActualPeriod = ordered.lastOrNull { period ->
            !period.startDate.isAfter(today) && (period.endDate?.let { !it.isBefore(today) } ?: true)
        }
        val currentPhase = when {
            currentActualPeriod != null -> CyclePhase.MENSTRUAL
            today == currentOvulation -> CyclePhase.OVULATION
            today in currentFertileStart..currentFertileEnd -> CyclePhase.FERTILE_WINDOW
            today >= currentPmsStart && today < nextPeriod -> CyclePhase.PMS
            today >= nextPeriod -> CyclePhase.LUTEAL_LATE
            today > currentOvulation -> if (ChronoUnit.DAYS.between(currentOvulation, today) <= 7) CyclePhase.LUTEAL_EARLY else CyclePhase.LUTEAL_LATE
            else -> CyclePhase.FOLLICULAR
        }
        val daysUntil = ChronoUnit.DAYS.between(today, nextPeriod)
        val outsideTypical = validRecent.count { it.days !in 21..35 }
        val monthsMissing = ChronoUnit.DAYS.between(anchor.startDate, today) >= 90
        val irregular = outsideTypical >= 2 || monthsMissing || outliers.isNotEmpty()
        return CyclePrediction(
            hasData = true,
            asOfDate = today,
            cycleLength = cycleLength,
            periodLength = periodLength,
            averageCycleLength = weightedAverage,
            standardDeviation = standardDeviation,
            dateToleranceDays = tolerance,
            confidence = confidence,
            samples = allSamples,
            outliers = outliers,
            currentCycleDay = cycleDay,
            currentPhase = currentPhase,
            nextPeriodDate = nextPeriod,
            daysUntilNextPeriod = daysUntil,
            daysLate = (-daysUntil).coerceAtLeast(0),
            currentOvulationDate = currentOvulation,
            currentFertileStart = currentFertileStart,
            currentFertileEnd = currentFertileEnd,
            currentPeakStart = currentPeakStart,
            currentPmsStart = currentPmsStart,
            predictedCycles = future,
            irregularityWarning = irregular,
            referencePeriodStart = anchor.startDate,
            lutealDays = luteal,
            actualPeriods = ordered,
        )
    }

    private fun detectOvulationFromLogs(logs: List<CycleDayLog>): LocalDate? {
        val positiveTest = logs.lastOrNull { log ->
            log.ovulationTest?.trim()?.lowercase()?.let { value ->
                value in setOf("positive", "high", "peak", "+", "positive lh", "surge")
            } == true
        }
        if (positiveTest != null) return positiveTest.date.plusDays(1)

        val readings = logs.mapNotNull { log -> log.bbtCelsius?.let { log.date to it } }.sortedBy { it.first }
        if (readings.size < 9) return null
        for (index in 8 until readings.size) {
            val baseline = readings.subList(index - 6, index).map { it.second }.average()
            val shifted = readings.subList(index, (index + 3).coerceAtMost(readings.size)).map { it.second }
            if (shifted.size >= 3 && shifted.average() >= baseline + 0.2) {
                return readings[index].first.minusDays(1)
            }
        }
        return null
    }
}
