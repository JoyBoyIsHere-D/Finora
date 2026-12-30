package dev.sprig

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth

enum class RepeatFrequency(val label: String) {
    DAILY("Daily"), WEEKLY("Weekly"), FORTNIGHTLY("Every 2 weeks"),
    MONTHLY("Monthly"), QUARTERLY("Quarterly"), YEARLY("Yearly");

    fun after(date: LocalDate, anchor: Int): LocalDate {
        val month = when (this) {
            DAILY -> return date.plusDays(1)
            WEEKLY -> return date.plusWeeks(1)
            FORTNIGHTLY -> return date.plusWeeks(2)
            MONTHLY -> YearMonth.from(date).plusMonths(1)
            QUARTERLY -> YearMonth.from(date).plusMonths(3)
            YEARLY -> YearMonth.from(date).plusYears(1)
        }
        return month.atDay(minOf(anchor, month.lengthOfMonth()))
    }
}

@Serializable
@Entity
data class RecurringSchedule(
    @PrimaryKey val id: String,
    val frequency: RepeatFrequency,
    val nextDay: Long,
    val anchor: Int,
    val endDay: Long?,
    val kind: Kind,
    val amount: Long,
    val account: String,
    val destination: String?,
    val category: String?,
    val title: String,
    val note: String,
    val withdrawalPrincipal: Long?
) {
    val nextDate: LocalDate get() = LocalDate.ofEpochDay(nextDay)

    fun occurrence(day: Long = nextDay) = Entry(
        id = "repeat-$id-$day", kind = kind, amount = amount, account = account,
        destination = destination, category = category, note = note, day = day, created = day * 86_400_000,
        title = title, pending = true, type = EntryType.RECURRING, withdrawalPrincipal = withdrawalPrincipal
    )

    fun validate() {
        require(id.isNotBlank() && nextDate.year in CALENDAR_YEARS && anchor in 1..31)
        require(endDay == null || (endDay >= nextDay && LocalDate.ofEpochDay(endDay).year in CALENDAR_YEARS))
        if (frequency in listOf(RepeatFrequency.MONTHLY, RepeatFrequency.QUARTERLY, RepeatFrequency.YEARLY)) {
            require(nextDate.dayOfMonth == minOf(anchor, nextDate.lengthOfMonth()))
        }
    }

    // Advance from the scheduled date, never from the day the user confirms it.
    fun advanceThrough(today: LocalDate, emit: (Entry) -> Unit): RecurringSchedule? {
        validate()
        var date = nextDate
        while (date <= today) {
            emit(occurrence(date.toEpochDay()))
            date = frequency.after(date, anchor)
            if (date.year !in CALENDAR_YEARS || (endDay != null && date.toEpochDay() > endDay)) return null
        }
        return copy(nextDay = date.toEpochDay())
    }

    companion object {
        fun from(entry: Entry, frequency: RepeatFrequency, endDay: Long?, previous: RecurringSchedule? = null) =
            RecurringSchedule(
                previous?.id ?: newId(), frequency, entry.day,
                if (previous?.nextDay == entry.day && previous.frequency == frequency) previous.anchor
                else entry.date.dayOfMonth,
                endDay, entry.kind, entry.amount, entry.account, entry.destination, entry.category,
                entry.title, entry.note, entry.withdrawalPrincipal
            )
    }
}
