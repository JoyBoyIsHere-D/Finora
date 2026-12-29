package dev.sprig

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

internal val CALENDAR_YEARS = 1900..2100
internal val TRANSACTION_DATE_ERROR =
    "Transaction dates must be between ${CALENDAR_YEARS.first} and ${CALENDAR_YEARS.last}"
internal class TransactionDateIssue : IllegalArgumentException(TRANSACTION_DATE_ERROR)

internal val FIRST_MONTH = YearMonth.of(CALENDAR_YEARS.first, 1)
internal val LAST_MONTH = YearMonth.of(CALENDAR_YEARS.last, 12)

internal fun YearMonth.pageIndex(): Int =
    FIRST_MONTH.until(coerceIn(FIRST_MONTH, LAST_MONTH), ChronoUnit.MONTHS).toInt()

internal fun YearMonth.defaultDate(today: LocalDate): LocalDate =
    if (this == YearMonth.from(today)) today else atDay(1)

internal fun pageAfterMonthChange(selected: Int, previous: Int, current: Int): Int =
    if (selected == previous) current else selected
