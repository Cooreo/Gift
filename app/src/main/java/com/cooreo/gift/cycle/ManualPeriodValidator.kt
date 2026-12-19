package com.cooreo.gift.cycle

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

data class ManualPeriod(val startDate: LocalDate, val endDate: LocalDate)

data class ManualValidation(
    val isValid: Boolean,
    val errors: List<ManualValidationError>,
    val warnings: List<ManualValidationWarning>,
    val cycleLengths: List<Int>,
    val averageCycleLength: Int?,
)

enum class ManualValidationError { FUTURE_DATE, END_BEFORE_START, OUT_OF_ORDER, OVERLAP, EMPTY }
enum class ManualValidationWarning { UNUSUAL_PERIOD_LENGTH, SHORT_CYCLE, LONG_CYCLE }

object ManualPeriodValidator {
    fun validate(periods: List<ManualPeriod>, today: LocalDate = LocalDate.now()): ManualValidation {
        val errors = mutableListOf<ManualValidationError>()
        val warnings = mutableListOf<ManualValidationWarning>()
        if (periods.isEmpty()) errors += ManualValidationError.EMPTY
        periods.forEach { period ->
            if (period.startDate.isAfter(today) || period.endDate.isAfter(today)) errors += ManualValidationError.FUTURE_DATE
            if (period.endDate.isBefore(period.startDate)) errors += ManualValidationError.END_BEFORE_START
            val days = ChronoUnit.DAYS.between(period.startDate, period.endDate).toInt() + 1
            if (days !in 2..10) warnings += ManualValidationWarning.UNUSUAL_PERIOD_LENGTH
        }
        val cycles = mutableListOf<Int>()
        periods.zipWithNext().forEach { (previous, next) ->
            if (!next.startDate.isAfter(previous.startDate)) errors += ManualValidationError.OUT_OF_ORDER
            if (!next.startDate.isAfter(previous.endDate)) errors += ManualValidationError.OVERLAP
            val length = ChronoUnit.DAYS.between(previous.startDate, next.startDate).toInt()
            if (length > 0) {
                cycles += length
                if (length < 15) warnings += ManualValidationWarning.SHORT_CYCLE
                if (length > 90) warnings += ManualValidationWarning.LONG_CYCLE
            }
        }
        return ManualValidation(
            isValid = errors.isEmpty(),
            errors = errors.distinct(),
            warnings = warnings.distinct(),
            cycleLengths = cycles,
            averageCycleLength = cycles.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
        )
    }
}
