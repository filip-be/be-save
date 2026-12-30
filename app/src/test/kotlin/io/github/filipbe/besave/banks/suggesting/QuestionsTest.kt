package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.FakeModel
import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.KINDS_OF_SHOPS
import io.github.filipbe.besave.categories.CategoryDraft
import io.github.filipbe.besave.categories.addCategory
import io.github.filipbe.besave.categories.retireCategory
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.orders.Item
import io.github.filipbe.besave.transactions.Direction
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestionsTest {
    private val ledger = ledgerOf()

    /** The wording was measured, so a change here needs a new check of the model. */
    @Test
    fun `asks in the words that were measured`() {
        val card = bankTransaction("20.00", "ZABKA Z1234 K.1", description = "ZABKA Z1234 K.1 POL 20,00 PLN 2026-12-23").copy(merchantCategoryCode = "5499")
        ledger.categoryOf(card).run {
            assertEquals("Płatność kartą, odbiorca: zabka z1234 k.1\nRodzaj sklepu: supermarkety i sklepy spożywcze", state)
            assertEquals("Co najpewniej sprzedaje ten odbiorca? Wybierz kategorię wydatku.", text)
            assertEquals(25, options.size)
            assertEquals(listOf("Czynsz: wspólnota, spółdzielnia, wynajem", "Internet i telefon: operatorzy, abonament"), options.take(2).map { it.second })
        }

        val atm = bankTransaction("200.00", description = "Wypłata\nz bankomatu")
        assertEquals("Płatność kartą\nTytuł: wypłata z bankomatu", ledger.categoryOf(atm).state)
        isSpentOrIncome(atm).run {
            assertEquals("Płatność kartą\nTytuł: wypłata z bankomatu", state)
            assertEquals("Czym jest ta płatność?", text)
        }

        val transfer = bankTransaction("900.00", "Anna Nowak", otherAccount = "123", description = "Czynsz")
        assertEquals("Przelew wychodzący, odbiorca: anna nowak\nTytuł: czynsz", ledger.categoryOf(transfer).state)
        assertEquals("Czym jest ten przelew?", isSpentOrIncome(transfer).text)

        val salary = bankTransaction("5000.00", "ACME", Direction.In, otherAccount = "123", description = "Pensja")
        ledger.categoryOf(salary).run {
            assertEquals("Przelew przychodzący, nadawca: acme\nTytuł: pensja", state)
            assertEquals("Do której kategorii przychodów należy ten przelew?", text)
            assertEquals(setOf("Wynagrodzenie", "Odsetki", "Inne przychody"), options.map { it.first.name }.toSet())
        }
        assertEquals("Przychód: wynagrodzenie, odsetki, sprzedaż albo pieniądze od innej osoby", isSpentOrIncome(salary).options.last().second)
    }

    @Test
    fun `asks about what was bought, and not who sold it`() {
        fun question(vararg names: String) = ledger.categoryOf(names.map { Item(it) })

        assertEquals("Kupiony przedmiot: Kasza gryczana", question("Kasza gryczana").state)
        assertEquals("Do której kategorii wydatków należy ten przedmiot?", question("Kasza gryczana").text)
        assertEquals("Kupione przedmioty: - Kasza\n- Mydło", question("Kasza", "Mydło").state)
        assertEquals("Do której kategorii wydatków należą te przedmioty?", question("Kasza", "Mydło").text)
    }

    @Test
    fun `describes an own Category by the Merchants in it, and leaves out retired ones`() {
        val group = ledger.groups.getValue("rozrywka")
        val withCat = ledger + addCategory(CategoryDraft("Kot", group), "Anna", NOON, id = "kot") + ledger.retireCategory(ledger.categories.getValue("leki"), "Anna", NOON)
        fun Ledger.meaningOfCat() =
            categoryOf(bankTransaction("1.00", "Kiosk")).options.associate { (category, meaning) -> category.id to meaning }["kot"]
        assertEquals("Kot", withCat.meaningOfCat())

        val shops = listOf("Kakadu", "Maxi Zoo").fold(withCat) { all, name -> all + all.addMerchant(listOf(name), name, "kot", "Anna", NOON) }
        assertEquals("Kot: kakadu, maxi zoo", shops.meaningOfCat())
        assertTrue(shops.categoryOf(bankTransaction("1.00", "Kiosk")).options.none { (category) -> category.id == "leki" })
    }

    @Test
    fun `asks about many options at once, and cuts nothing off 50 characters`() = runTest {
        val texts = List(60) { "option $it".padEnd(50, '.') }
        val model = FakeModel().apply { likely = { _, _ -> mapOf(texts[40] to 0.6, texts[3] to 0.2) } }
        val answer = model.answer(Question("state", "text", texts.mapIndexed { index, text -> index to "$text and more" }))

        assertEquals(listOf(40, 3), answer.take(2).map { it.first })
        assertEquals(listOf("state" to texts), model.asked)
    }

    @Test
    fun `cuts nothing off the texts of the starter Categories, also if Users add their own`() = runTest {
        var ledger = ledger
        repeat(5) { own ->
            val question = ledger.categoryOf(bankTransaction("1.00", "Kiosk"))
            val model = FakeModel()
            model.answer(question)

            assertEquals(question.options.map { it.second }.toSet(), model.asked.flatMap { it.second }.toSet())
            ledger += addCategory(CategoryDraft("Kot $own", ledger.groups.getValue("dom")), "Anna", NOON)
        }
    }

    @Test
    fun `shortens what is too long for the model`() = runTest {
        val model = FakeModel().apply {
            likely = { state, options ->
                require(state.length + options.sumOf { it.length } < 1_000)
                mapOf()
            }
        }
        val answer = model.answer(Question("🦁".repeat(500), "text", listOf(1 to "🦁".repeat(900), 2 to "🐯".repeat(900))))
        assertEquals(setOf(1, 2), answer.map { it.first }.toSet())
    }

    @Test
    fun `offers the likely kinds of shops, the best first`() = runTest {
        val model = FakeModel().apply { likely = { _, _ -> mapOf("weterynarze" to 0.2, "sklepy zoologiczne" to 0.7, "taksówki" to 0.05) } }
        val lists = model.kindsOfShopsFor("Kot").toList()

        assertEquals(listOf("sklepy zoologiczne", "weterynarze"), lists.last())
        assertEquals("Kategoria wydatków: Kot", model.asked.first().first)
        assertEquals(KINDS_OF_SHOPS, model.asked.flatMap { it.second } - setOf("żadne z powyższych"))
    }
}
