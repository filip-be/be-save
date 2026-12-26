package io.github.filipbe.besave.overview

import androidx.compose.runtime.getValue
import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.categories.retireCategory
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.income
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.refund
import io.github.filipbe.besave.versionsOf
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodOverviewTest {
    private val clothes = expense("300.00", LocalDate.parse("2026-11-15"), "ubrania")
    private val dinner = expense("60.00", LocalDate.parse("2026-11-30"), "restauracje")
    private val ledger = ledgerOf(
        expense("80.00", LocalDate.parse("2026-10-31"), "paliwo"),
        expense("200.00", LocalDate.parse("2026-11-01"), "zakupy-spozywcze"),
        clothes,
        dinner,
        refund("100.00", of = clothes, date = LocalDate.parse("2026-12-02")),
    )
    private val november = Period.Month(YearMonth.of(2026, 11))
    private val december = Period.Month(YearMonth.of(2026, 12))

    // @id:overview/period-overview/shows-a-month
    @Test
    fun `sums up a month by group, largest first`() {
        val overview = ledger.overview(november, RefundsCount.WithPurchase)

        assertEquals("460.00", overview.total.toString())
        assertEquals(listOf("Jedzenie 260.00", "Osobiste 200.00"), overview.groups.map { "${it.group.name} ${it.total}" })
    }

    // @id:overview/period-overview/shows-a-year-with-months
    @Test
    fun `sums up a year by month`() {
        val overview = ledger.overview(Period.WholeYear(Year.of(2026)), RefundsCount.WithPurchase)

        assertEquals("540.00", overview.total.toString())
        assertEquals(12, overview.months.size)
        assertEquals(listOf("80.00", "460.00", "0.00"), overview.months.takeLast(3).map { it.total.toString() })
    }

    // @id:overview/period-overview/switches-when-refunds-count
    @Test
    fun `counts Refunds with the purchase or when the money came back`() {
        fun totals(refundsCount: RefundsCount) =
            listOf(november, december).map { ledger.overview(it, refundsCount).total.toString() }

        assertEquals(listOf("460.00", "0.00"), totals(RefundsCount.WithPurchase))
        assertEquals(listOf("560.00", "-100.00"), totals(RefundsCount.WhenMoneyCameBack))
    }

    // @id:overview/period-overview/custom-period-includes-both-ends
    @Test
    fun `includes both ends of a custom Period`() {
        val period = Period.Custom(LocalDate.parse("2026-10-31"), LocalDate.parse("2026-11-01"))

        val overview = ledger.overview(period, RefundsCount.WithPurchase)

        assertEquals("280.00", overview.total.toString())
        assertEquals(
            listOf(MonthTotal(YearMonth.of(2026, 10), "80.00".toBigDecimal()), MonthTotal(YearMonth.of(2026, 11), "200.00".toBigDecimal())),
            overview.months,
        )
    }

    // @id:overview/period-overview/shows-an-empty-period
    @Test
    fun `has no groups for a Period without Transactions`() {
        val overview = ledger.overview(Period.Month(YearMonth.of(2026, 1)), RefundsCount.WithPurchase)

        assertTrue(overview.groups.isEmpty())
        assertEquals("0.00", overview.total.toString())
    }

    // @id:overview/period-overview/shows-income-and-what-is-left
    @Test
    fun `shows Income next to spending`() {
        val salary = income("1000.00", LocalDate.parse("2026-11-10"))
        val withIncome = ledger + versionsOf(listOf(salary))

        val overview = withIncome.overview(november, RefundsCount.WithPurchase)

        assertEquals("460.00", overview.total.toString())
        assertEquals("1000.00", overview.income!!.total.toString())
        assertEquals("540.00", overview.left.toString())
        assertEquals(listOf(salary), overview.income.categories.single().transactions)
        assertEquals("Bars show only spending", listOf("460.00"), overview.months.map { it.total.toString() })
        assertNull(withIncome.overview(december, RefundsCount.WithPurchase).income)
    }

    @Test
    fun `shows less than nothing left when more was spent than received`() {
        val withIncome = ledger + versionsOf(listOf(income("400.00", LocalDate.parse("2026-11-10"))))

        assertEquals("-60.00", withIncome.overview(november, RefundsCount.WithPurchase).left.toString())
    }

    @Test
    fun `counts Retired Categories like any other`() {
        val retired = ledger + ledger.retireCategory(ledger.categories.getValue("restauracje"), "Anna", NOON)

        assertEquals("460.00", retired.overview(november, RefundsCount.WithPurchase).total.toString())
    }
}
