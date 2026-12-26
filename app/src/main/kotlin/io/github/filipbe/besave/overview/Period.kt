package io.github.filipbe.besave.overview

import java.io.Serializable
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth

/** The days an Overview covers, including the first and the last one. Serializable, so that Android can restore it. */
sealed interface Period : Serializable {
    val first: LocalDate
    val last: LocalDate

    data class Month(val month: YearMonth) : Period {
        override val first: LocalDate get() = month.atDay(1)
        override val last: LocalDate get() = month.atEndOfMonth()
    }

    data class WholeYear(val year: Year) : Period {
        override val first: LocalDate get() = year.atDay(1)
        override val last: LocalDate get() = year.atMonth(12).atEndOfMonth()
    }

    data class Custom(override val first: LocalDate, override val last: LocalDate) : Period

    operator fun contains(date: LocalDate) = date in first..last

    fun months(): List<YearMonth> =
        generateSequence(YearMonth.from(first)) { it.plusMonths(1) }.takeWhile { it <= YearMonth.from(last) }.toList()
}
