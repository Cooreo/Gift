package com.cooreo.gift.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PredictionEngineTest {
    @Test
    fun noDataUsesNeutralFallbackWithoutClaimingARealPrediction() {
        val result = PredictionEngine.predict(emptyList(), today = LocalDate.parse("2025-01-01"))
        assertFalse(result.hasData)
        assertEquals(28, result.cycleLength)
        assertEquals(5, result.periodLength)
        assertEquals(PredictionConfidence.LOW, result.confidence)
        assertTrue(result.predictedCycles.isEmpty())
    }

    @Test
    fun recentCyclesAreWeightedTowardTheMostRecentAndSixForecastsAreReturned() {
        val periods = listOf(
            CyclePeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-01-05")),
            CyclePeriod(LocalDate.parse("2025-01-29"), LocalDate.parse("2025-02-02")),
            CyclePeriod(LocalDate.parse("2025-02-28"), LocalDate.parse("2025-03-04")),
        )
        val result = PredictionEngine.predict(periods, today = LocalDate.parse("2025-03-10"))
        assertEquals(29, result.cycleLength)
        assertEquals(29.333, result.averageCycleLength!!, 0.01)
        assertEquals(1, result.dateToleranceDays)
        assertEquals(LocalDate.parse("2025-03-29"), result.nextPeriodDate)
        assertEquals(6, result.predictedCycles.size)
        assertEquals(11, result.currentCycleDay)
        assertEquals(5, result.periodLength)
    }

    @Test
    fun cyclesOutsideFifteenToNinetyDaysAreFlaggedAndIgnored() {
        val periods = listOf(
            CyclePeriod(LocalDate.parse("2024-01-01")),
            CyclePeriod(LocalDate.parse("2024-01-29")),
            CyclePeriod(LocalDate.parse("2024-04-29")), // 91 days
            CyclePeriod(LocalDate.parse("2024-05-27"), LocalDate.parse("2024-05-31")),
        )
        val result = PredictionEngine.predict(periods, today = LocalDate.parse("2024-06-01"))
        assertEquals(listOf(28, 28), result.samples.filterNot { it.isOutlier }.map { it.days })
        assertEquals(listOf(91), result.outliers.map { it.days })
        assertEquals(28, result.cycleLength)
    }

    @Test
    fun latePeriodKeepsExpectedDateAndCountsDaysLate() {
        val result = PredictionEngine.predict(
            periods = listOf(CyclePeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-01-05"))),
            today = LocalDate.parse("2025-01-31"),
        )
        assertEquals(LocalDate.parse("2025-01-29"), result.nextPeriodDate)
        assertEquals(2L, result.daysLate)
        assertEquals(31, result.currentCycleDay)
        assertTrue(result.irregularityWarning.not())
    }

    @Test
    fun positiveOvulationTestCorrectsEstimatedOvulationAndFertileWindow() {
        val result = PredictionEngine.predict(
            periods = listOf(CyclePeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-01-05"))),
            logs = listOf(CycleDayLog(LocalDate.parse("2025-01-14"), ovulationTest = "positive")),
            today = LocalDate.parse("2025-01-14"),
        )
        assertEquals(LocalDate.parse("2025-01-15"), result.currentOvulationDate)
        assertEquals(LocalDate.parse("2025-01-10"), result.currentFertileStart)
        assertEquals(LocalDate.parse("2025-01-16"), result.currentFertileEnd)
    }

    @Test
    fun projectedOvulationFallsInsideTheCycleFollowingTheProjectedPeriodStart() {
        val result = PredictionEngine.predict(
            periods = listOf(CyclePeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-01-05"))),
            today = LocalDate.parse("2025-01-10"),
        )
        val nextCycle = result.predictedCycles.first()
        assertEquals(LocalDate.parse("2025-01-29"), nextCycle.startDate)
        assertEquals(LocalDate.parse("2025-02-12"), nextCycle.ovulationDate)
        assertEquals(CyclePhase.OVULATION, result.phaseFor(nextCycle.ovulationDate))
        assertEquals(null, result.standardDeviation)
    }

    @Test
    fun aMissedExpectedPeriodDoesNotLeaveTheCurrentPhaseStuckInPmsOrProjectedMenstruation() {
        val result = PredictionEngine.predict(
            periods = listOf(CyclePeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-01-05"))),
            today = LocalDate.parse("2025-02-03"),
        )
        assertEquals(CyclePhase.LUTEAL_LATE, result.currentPhase)
        assertEquals(CyclePhase.LUTEAL_LATE, result.phaseFor(LocalDate.parse("2025-02-03")))
        assertEquals(5L, result.daysLate)
    }

    @Test
    fun anOpenPeriodRemainsActiveThroughTodayUntilAnEndDateIsRecorded() {
        val result = PredictionEngine.predict(
            periods = listOf(CyclePeriod(LocalDate.parse("2025-01-01"))),
            today = LocalDate.parse("2025-01-10"),
        )
        assertEquals(CyclePhase.MENSTRUAL, result.currentPhase)
        assertEquals(CyclePhase.MENSTRUAL, result.phaseFor(LocalDate.parse("2025-01-10")))
        assertEquals(CyclePhase.FERTILE_WINDOW, result.phaseFor(LocalDate.parse("2025-01-11")))
    }

    @Test
    fun phasesIncludeMenstrualFertileOvulationAndPms() {
        val result = PredictionEngine.predict(
            periods = listOf(CyclePeriod(LocalDate.parse("2025-01-01"), LocalDate.parse("2025-01-05"))),
            today = LocalDate.parse("2025-01-10"),
        )
        assertEquals(CyclePhase.MENSTRUAL, result.phaseFor(LocalDate.parse("2025-01-03")))
        assertEquals(CyclePhase.FERTILE_WINDOW, result.phaseFor(LocalDate.parse("2025-01-10")))
        assertEquals(CyclePhase.OVULATION, result.phaseFor(LocalDate.parse("2025-01-15")))
        assertEquals(CyclePhase.PMS, result.phaseFor(LocalDate.parse("2025-01-24")))
    }
}
