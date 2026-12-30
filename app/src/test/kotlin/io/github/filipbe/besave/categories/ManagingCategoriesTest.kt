package io.github.filipbe.besave.categories

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.overview.Period
import io.github.filipbe.besave.overview.RefundsCount
import io.github.filipbe.besave.overview.overview
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagingCategoriesTest {
    private val lastMonth = TODAY.minusMonths(1)
    private val transport = starterLedger.groups.getValue("transport")

    // @id:categories/managing-categories/adds-a-category
    @Test
    fun `offers a new Category in a new group`() {
        val withGroup = starterLedger + addGroup("Zwierzęta ", "Anna", NOON)
        val group = withGroup.groups.values.single { it.name == "Zwierzęta" }
        assertFalse("A group without Categories is not offered", group in withGroup.pickableCategories(forIncome = false))

        val ledger = withGroup + addCategory(CategoryDraft("Weterynarz", group), "Anna", NOON)

        assertEquals(listOf("Weterynarz"), ledger.pickableCategories(forIncome = false).getValue(group).map { it.name })
    }

    // @id:categories/managing-categories/income-stays-apart
    @Test
    fun `keeps Categories for Income and for Expenses apart`() {
        val income = starterLedger.groups.getValue(INCOME_GROUP_ID)

        assertEquals(listOf(income), starterLedger.groupsOnTheSideOf(income))
        assertEquals(starterLedger.sortedGroups() - income, starterLedger.groupsOnTheSideOf(transport))
        assertEquals(setOf(income), starterLedger.pickableCategories(forIncome = true).keys)
    }

    // @id:categories/managing-categories/renaming-changes-past-transactions
    @Test
    fun `renames a Category in the past too`() {
        val ledger = ledgerOf(expense("50.00", lastMonth, "wyjscia"))
        val category = ledger.categories.getValue("wyjscia")

        val renamed = ledger + ledger.editCategory(category, CategoryDraft("Kino i koncerty", groupOf(ledger, category), category.description), "Anna", NOON)

        assertEquals("Kino i koncerty", renamed.lastMonthsGroups().single().categories.single().category.name)
    }

    // @id:categories/managing-categories/moving-changes-past-totals
    @Test
    fun `moves a Category with its past`() {
        val ledger = ledgerOf(expense("100.00", lastMonth, "wakacje-i-podroze"))

        val moved = ledger + ledger.categories.getValue("wakacje-i-podroze").let { ledger.editCategory(it, CategoryDraft(it.name, transport, it.description), "Anna", NOON) }

        val group = moved.lastMonthsGroups().single()
        assertEquals("Transport", group.group.name)
        assertEquals("100.00", group.total.toString())
    }

    // @id:categories/managing-categories/retired-category-keeps-its-past
    // @id:categories/managing-categories/brings-back-a-retired-category
    @Test
    fun `retires a Category and brings it back`() {
        val ledger = ledgerOf(expense("50.00", lastMonth, "bilety"))

        val retired = ledger + ledger.retireCategory(ledger.categories.getValue("bilety"), "Anna", NOON)
        assertFalse(retired.offers("bilety"))
        assertEquals("Bilety", retired.lastMonthsGroups().single().categories.single().category.name)

        val back = retired + retired.bringBackCategory(retired.categories.getValue("bilety"), "Anna", NOON)
        assertTrue(back.offers("bilety"))
    }

    // @id:categories/managing-categories/refuses-empty-and-taken-names
    @Test
    fun `refuses empty and taken names of Categories`() {
        fun problemWith(name: String) = starterLedger.categoryNameProblem(name, transport)

        assertEquals(NameProblem.Missing, problemWith(""))
        assertEquals(NameProblem.Missing, problemWith("  "))
        assertEquals(NameProblem.Taken("Paliwo", transport), problemWith("Paliwo"))
        assertEquals(NameProblem.Taken("Paliwo", transport), problemWith(" paliwo "))
        assertNull("Free in this group", problemWith("Hobby"))
    }

    @Test
    fun `a Category keeps its own name but cannot take it to a group that has it`() {
        val ledger = starterLedger + addCategory(CategoryDraft("Paliwo", starterLedger.groups.getValue("dom")), "Anna", NOON)
        val fuel = ledger.categories.getValue("paliwo")

        assertNull(ledger.categoryNameProblem("PALIWO", transport, fuel))
        assertEquals(
            NameProblem.Taken("Paliwo", ledger.groups.getValue("dom")),
            ledger.categoryNameProblem("Paliwo", ledger.groups.getValue("dom"), fuel),
        )
    }

    // @id:categories/managing-categories/says-what-belongs
    @Test
    fun `keeps what a User says, also if it is nothing`() {
        val added = starterLedger + addCategory(CategoryDraft("Kot", transport, " karma, żwirek "), "Anna", NOON)
        assertEquals("karma, żwirek", added.categories.values.single { it.name == "Kot" }.description)

        val fuel = starterLedger.categories.getValue("paliwo")
        assertEquals("stacje paliw", fuel.description)
        fun edited(text: String, of: Category = fuel) =
            (starterLedger + starterLedger.editCategory(of, CategoryDraft("Tankowanie", transport, text), "Anna", NOON)).categories.getValue("paliwo")

        assertEquals("Orlen", edited("Orlen").description)
        assertEquals("", edited("").description)
        assertEquals("", edited("", of = edited("")).description)
        assertNull("BeSave's own text can still get better", edited(fuel.description).whatBelongs)
    }

    @Test
    fun `says what belongs in each starter Category`() {
        assertEquals(starterLedger.categories.keys, STARTER_TEXTS.keys)
    }

    @Test
    fun `refuses empty and taken names of groups`() {
        assertEquals(NameProblem.Missing, starterLedger.groupNameProblem(" "))
        assertEquals(NameProblem.Taken("Dom", group = null), starterLedger.groupNameProblem("dom"))
        assertNull(starterLedger.groupNameProblem("DOM", starterLedger.groups.getValue("dom")))
    }

    private fun Ledger.lastMonthsGroups() =
        overview(Period.Month(YearMonth.from(lastMonth)), RefundsCount.WithPurchase).groups

    private fun Ledger.offers(categoryId: String) = pickableCategories(forIncome = false).values.flatten().any { it.id == categoryId }

    private fun groupOf(ledger: Ledger, category: Category) = ledger.groups.getValue(category.groupId)
}
