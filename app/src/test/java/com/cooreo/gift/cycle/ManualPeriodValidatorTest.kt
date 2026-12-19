package com.cooreo.gift.cycle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ManualPeriodValidatorTest {
    private val today = LocalDate.parse("2025-05-01")

    @Test
    fun acceptsThreeChronologicalPeriodsAndComputesCycleGaps() {
        val result = ManualPeriodValidator.validate(
            listOf(
                ManualPeriod(LocalDate.parse("2025-02-01"), LocalDate.parse("2025-02-05")),
                ManualPeriod(LocalDate.parse("2025-03-02"), LocalDate.parse("2025-03-06")),
                ManualPeriod(LocalDate.parse("2025-03-31"), LocalDate.parse("2025-04-04")),
            ),
            today,
        )
        assertTrue(result.isValid)
        assertEquals(listOf(29, 29), result.cycleLengths)
        assertEquals(29, result.averageCycleLength)
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun flagsFutureDatesWithoutSilentlyChangingInput() {
        val result = ManualPeriodValidator.validate(
            listOf(ManualPeriod(LocalDate.parse("2025-05-02"), LocalDate.parse("2025-05-06"))),
            today,
        )
        assertFalse(result.isValid)
        assertTrue(ManualValidationError.FUTURE_DATE in result.errors)
    }

    @Test
    fun rejectsOverlapsAndOutOfOrderDates() {
        val result = ManualPeriodValidator.validate(
            listOf(
                ManualPeriod(LocalDate.parse("2025-03-10"), LocalDate.parse("2025-03-15")),
                ManualPeriod(LocalDate.parse("2025-03-14"), LocalDate.parse("2025-03-18")),
            ),
            today,
        )
        assertFalse(result.isValid)
        assertTrue(ManualValidationError.OVERLAP in result.errors)
    }

    @Test
    fun warnsForPlausibilityButAllowsShortPeriodAndCycle() {
        val result = ManualPeriodValidator.validate(
            listOf(
                ManualPeriod(LocalDate.parse("2025-04-01"), LocalDate.parse("2025-04-01")),
                ManualPeriod(LocalDate.parse("2025-04-12"), LocalDate.parse("2025-04-12")),
            ),
            today,
        )
        assertTrue(result.isValid)
        assertTrue(ManualValidationWarning.UNUSUAL_PERIOD_LENGTH in result.warnings)
        assertTrue(ManualValidationWarning.SHORT_CYCLE in result.warnings)
    }
}
