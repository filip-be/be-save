package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.FakeModel
import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.importing.recogniseWaiting
import io.github.filipbe.besave.banks.reviewing.Decision
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.dismiss
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.banks.reviewing.jointDecision
import io.github.filipbe.besave.categories.CategoryDraft
import io.github.filipbe.besave.categories.addCategory
import io.github.filipbe.besave.categories.retireCategory
import io.github.filipbe.besave.dividedInto
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.askAbout
import io.github.filipbe.besave.merchants.editMerchant
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.namesInDoubt
import io.github.filipbe.besave.merchants.similarMerchants
import io.github.filipbe.besave.merchants.takeNameOut
import io.github.filipbe.besave.orders.Item
import io.github.filipbe.besave.orders.Order
import io.github.filipbe.besave.orders.OriginalPayment
import io.github.filipbe.besave.orders.Seller
import io.github.filipbe.besave.orders.sellersSharing
import io.github.filipbe.besave.overview.Period
import io.github.filipbe.besave.overview.RefundsCount
import io.github.filipbe.besave.overview.overview
import io.github.filipbe.besave.part
import io.github.filipbe.besave.refund
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.splitting.divide
import io.github.filipbe.besave.transactions.transactions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.YearMonth
import kotlin.random.Random
import kotlinx.coroutines.runBlocking

private const val FOOD = "zakupy-spozywcze"

/** What BeSave makes of what waits, with a stand-in for the model. */
class SuggestionTest {
    private val model = FakeModel().apply { knows() }
    private var answers = Answers()

    // ---- Expenses, Incomes and Own Transfers

    // @id:banks/suggestions/accepts-with-one-tap
    @Test
    fun `makes a Merchant with its Category, once a User agrees`() {
        model.knows("grasso" to "Restauracje")
        val ledger = ledgerOf(bankTransaction("45.00", "Pizzeria Da Grasso"), bankTransaction("30.00", "PIZZERIA DA GRASSO"))
        val suggestion = ledger.suggestions().single()
        assertTrue(suggestion.isSure)

        val accepted = ledger.received(ledger.accept(listOf(suggestion), answers, "Anna", NOON))
        assertEquals(listOf("restauracje" to "Anna", "restauracje" to "Anna"), accepted.expenses.values.map { it.categoryId to it.savedBy })
        assertEquals("restauracje", accepted.recognise(bankTransaction("1.00", "Pizzeria Da Grasso"))?.let { (it as Expense).categoryId })
        assertTrue(accepted.toReview.isEmpty())
    }

    // @id:banks/suggestions/counts-only-once-accepted
    @Test
    fun `counts nothing before a User agrees`() {
        model.knows("grasso" to "Restauracje")
        val ledger = ledgerOf(bankTransaction("45.00", "Pizzeria Da Grasso", day = TODAY))
        assertTrue(ledger.suggestions().single().isSure)

        assertTrue(ledger.transactions.isEmpty())
        assertTrue(ledger.overview(Period.Month(YearMonth.from(TODAY)), RefundsCount.WithPurchase).groups.isEmpty())
    }

    // @id:banks/suggestions/what-it-is
    @Test
    fun `suggests an Income, and an Own Transfer without a name`() {
        model.knows("pensja" to "Wynagrodzenie", own = setOf("bankomatu"))
        val salary = bankTransaction("6000.00", "ACME SP. Z O.O.", Direction.In, description = "Pensja", otherAccount = "123")
        val cash = bankTransaction("200.00", description = "Wypłata z bankomatu")
        val ledger = ledgerOf(salary, cash)

        assertEquals(listOf(Decision.Income to listOf("Wynagrodzenie"), Decision.OwnTransfer to emptyList()), ledger.suggestions().map { it.decision to it.categories.take(1).map { it.name } })
        val accepted = ledger.received(ledger.accept(ledger.suggestions(), answers, "Anna", NOON))
        assertEquals("ACME SP. Z O.O." to "wynagrodzenie", accepted.incomes.values.single().let { it.payer to it.categoryId })
        assertEquals(cash.id, accepted.ownTransfers.values.single().id)
    }

    @Test
    fun `takes money back from an account for an Own Transfer if the Users moved money there`() {
        val saved = bankTransaction("500.00", "Jan Kowalski", otherAccount = "123", day = TODAY.minusDays(9))
        val ledger = ledgerOf(saved).let { it + it.decide(saved, jointDecision(saved, Decision.OwnTransfer, null, "", null, "Anna", NOON), NOON) }
        val back = bankTransaction("200.00", "Moje oszczędności", Direction.In, otherAccount = "123")

        val waiting = ledger + ledgerWith(listOf(back))
        val suggestion = waiting.suggestions().single()
        assertEquals(Decision.OwnTransfer to true, suggestion.decision to suggestion.isSure)
        assertTrue("Nothing to ask the model", model.asked.isEmpty())
        assertTrue(waiting.received(waiting.accept(listOf(suggestion), answers, "Ben", NOON)).toReview.isEmpty())

        val other = ledger + ledgerWith(listOf(back.copy(otherAccount = "456")))
        assertEquals(Decision.Income, other.suggestions().single().decision)
    }

    @Test
    fun `offers the likely ones if the model is not sure`() {
        fun suggestionFor(kind: Double, category: Double): Suggestion {
            answers = Answers()
            model.likely = { _, options ->
                when {
                    options.size == 2 -> mapOf(options.last() to kind)
                    options.size == 3 -> mapOf(options.first() to 1.0)
                    else -> mapOf(options.first { "Hobby" in it } to category, options.first { "Prezenty" in it } to (1 - category) * 0.9, options.first { "Leki" in it } to (1 - category) * 0.09)
                }
            }
            return ledgerOf(bankTransaction("20.00", "Kiosk")).suggestions().single()
        }

        assertTrue(suggestionFor(kind = 0.9, category = 0.9).isSure)
        val unsure = suggestionFor(kind = 0.9, category = 0.89)
        assertFalse(unsure.isSure)
        assertNull(unsure.sureCategoryId)
        assertEquals(listOf("Hobby", "Prezenty", "Leki"), unsure.categories.map { it.name })
        assertFalse(suggestionFor(kind = 0.89, category = 0.95).isSure)
        assertEquals(Decision.OwnTransfer to 3, suggestionFor(kind = 0.2, category = 0.95).let { it.decision to it.categories.size })
        assertFalse(suggestionFor(kind = 0.2, category = 0.95).isSure)
        val moved = suggestionFor(kind = 0.1, category = 0.3)
        assertTrue(moved.isSure)
        assertNull("Not if the User says that it is an Expense", moved.sureCategoryId)
    }

    /** Its name or the bank has to say something about the shop. */
    @Test
    fun `suggests nothing about payments that say nothing`() {
        model.likely = { _, options -> mapOf((options.find { "Leki" in it } ?: options.last()) to 0.95) }
        val nothing = arrayOf(
            bankTransaction("1.00"),
            bankTransaction("2.00", description = "Płatność BLIK"),
            bankTransaction("3.00", "ALLEGRO", description = "Zamówienie"),
            bankTransaction("4.00", "PayU", Direction.In),
        )
        assertTrue(ledgerOf(*nothing).suggestions().isEmpty())

        val card = bankTransaction("5.00", description = "Płatność kartą").copy(merchantCategoryCode = "5912")
        assertEquals("Nobody says who got it", "Leki" to false, ledgerOf(card).suggestions().single().let { it.categories.first().name to it.isSure })
    }

    // @id:banks/suggestions/own-categories
    @Test
    fun `suggests only what is in the list of Categories now`() {
        val start = ledgerOf(bankTransaction("20.00", "Kakadu"))
        val ledger = start + addCategory(CategoryDraft("Kot", start.groups.getValue("rozrywka")), "Anna", NOON) + start.retireCategory(start.categories.getValue("leki"), "Anna", NOON)
        model.knows("kakadu" to "Kot")
        assertEquals("Kot", ledger.suggestions().single().categories.first().name)

        val offered = model.asked.maxBy { (_, options) -> options.size }.second
        assertTrue("Kot" in offered)
        assertTrue(offered.none { it.startsWith("Leki") })
        assertTrue("They are not from the same question any more", ledger.findSuggestions(answers).isNotEmpty() && start.findSuggestions(answers).isEmpty())
    }

    // ---- Open questions

    // @id:banks/suggestions/open-question
    // @id:banks/suggestions/similar-new-names
    @Test
    fun `is never sure while the Review has something to ask`() {
        model.knows("a" to "Zakupy", "e" to "Zakupy", services = setOf("shopee"))
        val shop = ledgerOf().let { it + it.addMerchant(listOf("ZABKA Z1234"), "Żabka", FOOD, "Anna", NOON) }
        fun isSure(vararg names: String) = (shop + ledgerWith(names.map { bankTransaction("10.00", it) })).run { suggestions().map { it.isSure } }

        assertEquals("Is it Żabka?", listOf(false), isSure("ZABKA POLSKA"))
        assertEquals("Always ask?", listOf(false), isSure("Shopee"))
        assertEquals("Are they one Merchant?", listOf(false, false, true), isSure("KINO MUZA", "KINO MUZA BAR", "Piekarnia"))
        assertTrue((shop + ledgerWith(listOf(bankTransaction("10.00", "Shopee")))).suggestions().single().asksAlways)
    }

    @Test
    fun `is not sure about a Merchant that would get another Category from now on`() {
        model.knows("kiosk" to "Prezenty")
        val shop = ledgerOf().let { it + it.addMerchant(listOf("Kiosk"), "Kiosk", "hobby", "Anna", NOON) }
        val retired = shop + shop.retireCategory(shop.categories.getValue("hobby"), "Anna", NOON) + ledgerWith(listOf(bankTransaction("10.00", "Kiosk")))

        assertEquals(listOf("Prezenty" to false), retired.suggestions().map { it.categories.first().name to it.isSure })
    }

    @Test
    fun `is not sure without an amount in PLN, or about money from a Merchant`() {
        model.knows("a" to "Inne przychody", "hotel" to "Wakacje i podróże")
        val shop = ledgerOf().let { it + it.addMerchant(listOf("Zalando"), "Zalando", "ubrania-i-obuwie", "Anna", NOON) }
        val waiting = listOf(bankTransaction("10.00", "Hotel", currency = "XYZ", amountPLN = null), bankTransaction("10.00", "Zalando", Direction.In))

        val suggestions = (shop + ledgerWith(waiting)).suggestions()
        assertEquals(setOf(Decision.Expense to false, Decision.Income to false), suggestions.map { it.decision to it.isSure }.toSet())
    }

    // @id:banks/suggestions/unsure-income
    @Test
    fun `is not sure about an Income that may be money back from a shop`() {
        model.knows("decathlon" to "Inne przychody", "" to "Wynagrodzenie")
        val shop = ledgerOf().let { it + it.addMerchant(listOf("Zalando"), "Zalando", "ubrania-i-obuwie", "Anna", NOON) }
        fun from(name: String, vararg others: BankTransaction) = (shop + ledgerWith(others.asList() + bankTransaction("80.00", name, Direction.In, description = "Refund order 10203")))
            .suggestions().single { it.waiting.first.direction == Direction.In }.let { it.categories.first().name to it.isSure }

        assertEquals("Its name may be Zalando", "Wynagrodzenie" to false, from("ZALANDO POLSKA"))
        assertEquals("It fits nowhere else", "Inne przychody" to false, from("DECATHLON"))
        assertEquals("The shop itself still waits", "Wynagrodzenie" to false, from("EMPIK S.A.", bankTransaction("80.00", "EMPIK MARSZALKOWSKA")))
        assertEquals("Wynagrodzenie" to true, from("ACME SP. Z O.O."))
    }

    // ---- Refunds

    // @id:banks/suggestions/what-it-is
    @Test
    fun `suggests the Refund of the only Expense with the same amount`() {
        val (ledger, spent) = shopping("80.00" to 9, "200.00" to 5)
        val waiting = ledger + ledgerWith(listOf(bankTransaction("80.00", "ZALANDO", Direction.In)))
        val suggestion = waiting.suggestions().single()

        assertEquals(Triple(Decision.Refund, spent[0].id, true), Triple(suggestion.decision, suggestion.refundOf?.expense?.id, suggestion.isSure))
        val accepted = waiting.received(waiting.accept(listOf(suggestion), answers, "Anna", NOON))
        assertEquals(spent[0].id to "80.00", accepted.refunds.values.single().let { it.expenseId to "${it.amountPLN}" })
        assertTrue(model.asked.isEmpty())
    }

    // @id:banks/suggestions/unsure-refund
    @Test
    fun `is not sure about a Refund that fits no Expense exactly`() {
        val (ledger, spent) = shopping("200.00" to 5, "50.00" to 4)
        val suggestion = (ledger + ledgerWith(listOf(bankTransaction("80.00", "Zalando", Direction.In)))).suggestions().single()

        assertEquals(Triple(Decision.Refund, spent[0].id, false), Triple(suggestion.decision, suggestion.refundOf?.expense?.id, suggestion.isSure))
    }

    @Test
    fun `suggests each Expense for one Refund at a time`() {
        val (ledger, spent) = shopping("80.00" to 9, "80.00" to 5, "30.00" to 4)
        fun refunds(vararg amounts: String, among: Ledger = ledger) = (among + ledgerWith(amounts.map { bankTransaction(it, "Zalando", Direction.In) })).suggestions()
            .map { Triple("${it.waiting.first.amountPLN}", it.refundOf?.expense?.id, it.isSure) }.toSet()

        assertEquals("The latest of two", setOf(Triple("80.00", spent[1].id, false)), refunds("80.00"))
        assertEquals("One each", setOf(spent[0].id, spent[1].id), refunds("80.00", "80.00").map { it.second }.toSet())
        // The exact one is left to the money that fits.
        assertEquals(setOf(Triple("30.00", spent[2].id, true), Triple("20.00", spent[1].id, false)), refunds("20.00", "30.00"))
        val returned = ledger + ledgerWith(listOf(refund("80.00", of = spent[1])))
        assertEquals("One has its Refund", setOf(Triple("80.00", spent[0].id, true)), refunds("80.00", among = returned))
        assertTrue("Earlier than the Expense", (ledger + ledgerWith(listOf(bankTransaction("80.00", "Zalando", Direction.In, day = TODAY.minusDays(20))))).suggestions().none { it.refundOf != null })
    }

    @Test
    fun `suggests the Refund of a Part at its own Merchant`() {
        val soap = part("30.00", "kosmetyki", "Mydlarnia")
        val order = expense("100.00", TODAY.minusDays(9)).copy(merchant = "Allegro").dividedInto(soap, part("70.00", FOOD, "Spiżarnia"))
        val shop = ledgerOf(order).let { it + it.addMerchant(listOf("Mydlarnia"), "Mydlarnia", "kosmetyki", "Anna", NOON) }
        val waiting = shop + ledgerWith(listOf(bankTransaction("30.00", "Mydlarnia", Direction.In)))
        val suggestion = waiting.suggestions().single()

        assertEquals(Triple(order.id, soap.id, true), Triple(suggestion.refundOf?.expense?.id, suggestion.refundOf?.partId, suggestion.isSure))
        assertEquals(soap.id, waiting.received(waiting.accept(listOf(suggestion), answers, "Anna", NOON)).refunds.values.single().partId)
    }

    // ---- What emails say

    // @id:banks/suggestions/uses-what-was-bought
    @Test
    fun `goes by what was bought and not by the name of the seller`() {
        model.knows("papier" to "Sprzątanie", "telefony" to "Internet")
        val payment = bankTransaction("30.00", "ALLEGRO")
        val ledger = ledgerOf(payment, order(payment, seller("Telefony Nowak", "30.00", item("Papier toaletowy", "30.00"))))

        val suggestion = ledger.suggestions().single()
        assertEquals(Triple("Telefony Nowak", "Sprzątanie", true), Triple(suggestion.waiting.name, suggestion.categories.first().name, suggestion.isSure))
        assertEquals("It is spent, whoever got it", 2, model.asked.size)
        assertEquals("sprzatanie", ledger.received(ledger.accept(listOf(suggestion), answers, "Anna", NOON)).expenses.values.single().categoryId)
    }

    // @id:banks/suggestions/known-merchant-keeps-its-category
    @Test
    fun `asks nothing about a known seller, whatever it sells`() {
        val payment = bankTransaction("30.00", "ALLEGRO")
        val start = ledgerOf(payment)
        val ledger = start.received(start.addMerchant(listOf("Telefony Nowak"), "Telefony Nowak", FOOD, "Anna", NOON) + ledgerWith(listOf(order(payment, seller("Telefony Nowak", "30.00", item("Etui na telefon", "30.00"))))))

        assertEquals("Telefony Nowak" to FOOD, ledger.expenses.values.single().let { it.merchant to it.categoryId })
        assertTrue(ledger.suggestions().isEmpty() && model.asked.isEmpty())
    }

    @Test
    fun `takes the text of a Payment Notice for a product only at a marketplace`() {
        model.knows("rower" to "Hobby", "sklep" to "Ubrania i obuwie")
        val (bicycle, shop) = List(2) { bankTransaction("30.00", "PayU") }
        val ledger = ledgerOf(
            bicycle, order(bicycle, seller("GRUPA OLX SP. Z O.O.", "30.00", item("Rower dziecięcy"))),
            shop, order(shop, seller("Sklep Internetowy", "30.00", item("Zamówienie 12/3"))),
        )
        assertEquals(mapOf(shop.id to "Ubrania i obuwie", bicycle.id to "Hobby"), ledger.suggestions().associate { it.waiting.first.id to it.categories.first().name })
        assertTrue(model.asked.none { (state) -> "Zamówienie" in state })
        val accepted = ledger.received(ledger.accept(ledger.suggestions(), answers, "Anna", NOON))
        assertTrue("OLX goes on asking", accepted.alwaysAsks("OLX") && accepted.toReview.isEmpty())
    }

    @Test
    fun `makes one Expense of a payment to several sellers once all of them are accepted`() {
        model.knows("mydło" to "Kosmetyki", "kasza" to "Zakupy", "ryż" to "Zakupy")
        val (both, one) = listOf(bankTransaction("50.00", "ALLEGRO"), bankTransaction("10.00", "ALLEGRO"))
        val ledger = ledgerOf(
            both, order(both, seller("Mydlarnia", "20.00", item("Mydło", "20.00")), seller("Spiżarnia", "30.00", item("Kasza", "30.00"))),
            one, order(one, seller("Spiżarnia", "10.00", item("Ryż", "10.00"))),
        )
        val (pantry, soap) = ledger.suggestions()
        assertEquals(listOf("Spiżarnia" to 2, "Mydlarnia" to 1), listOf(pantry, soap).map { it.waiting.name to it.waiting.bankTransactions.size })

        val half = ledger.received(ledger.accept(listOf(pantry), answers, "Anna", NOON))
        assertEquals(setOf(both.id), half.toReview.keys)
        for (accepted in listOf(half.received(half.accept(half.suggestions(), answers, "Ben", NOON)), ledger.received(ledger.accept(listOf(pantry, soap), answers, "Anna", NOON)))) {
            assertTrue(accepted.toReview.isEmpty())
            assertEquals(setOf("kosmetyki", FOOD), accepted.expenses.getValue(both.id).parts.map { it.categoryId }.toSet())
        }
    }

    @Test
    fun `suggests nothing for a payment that several sellers share if one of them always asks`() {
        model.knows("a" to "Hobby", "o" to "Hobby")
        val payment = bankTransaction("50.00", "ALLEGRO")
        val start = ledgerOf(payment, order(payment, seller("Bazar", "20.00", item("Lampa", "20.00")), seller("Spiżarnia", "30.00", item("Kasza", "30.00"))))
        assertTrue((start + start.askAbout(listOf("Bazar"), null, "Anna", NOON)).suggestions().isEmpty())
    }

    @Test
    fun `is sure about the Refund that an email names`() {
        val service = expense("90.00", TODAY.minusDays(9)).copy(merchant = "Kino Muza")
        val other = expense("30.00", TODAY.minusDays(8)).copy(merchant = "PayU")
        val back = bankTransaction("30.00", "PayU", Direction.In)
        val notice = order(back).copy(refundOf = OriginalPayment("90.00".toBigDecimal(), service.date))
        val suggestion = ledgerOf(service, other, back, notice).suggestions().single()
        assertEquals(service.id to true, suggestion.refundOf?.expense?.id to suggestion.isSure)

        assertTrue("The Expense that it names is not there", ledgerOf(other, back, notice).suggestions().isEmpty())
    }

    @Test
    fun `follows an Order that arrives later`() {
        model.knows("papier" to "Zakupy", "abc" to "Hobby")
        val payment = bankTransaction("30.00", "ABC SP. Z O.O.")
        val ledger = ledgerOf(payment)
        val seen = ledger.suggestions()
        assertEquals("Hobby", seen.single().categories.first().name)

        val later = ledger + ledgerWith(listOf(order(payment, seller("ABC SP. Z O.O.", "30.00", item("Papier", "30.00")))))
        assertEquals("Not known yet", 0, later.findSuggestions(answers).size)
        assertEquals("Zakupy spożywcze", later.suggestions().single().categories.first().name)
        assertEquals(Ledger(), later.accept(seen, answers, "Anna", NOON))
    }

    // ---- What has changed since the User saw it

    // @id:banks/suggestions/changed-meanwhile
    @Test
    fun `saves only what the User has seen`() {
        model.knows("a" to "Zakupy")
        val ledger = ledgerOf(bankTransaction("1.00", "Alfa"), bankTransaction("2.00", "Barka"), bankTransaction("3.00", "Cukiernia"))
        val seen = ledger.suggestions()
        assertEquals(3, seen.size)

        val alfa = ledger.toReview.values.first { it.name == "Alfa" }
        val decided = ledger.received(ledger.decide(alfa, expense("1.00", categoryId = "prezenty", by = "Ben"), NOON))
        val changed = decided + ledgerWith(listOf(bankTransaction("4.00", "Barka")))
        val saved = changed.received(changed.accept(seen, changed.answered(), "Anna", NOON))
        assertEquals(mapOf("Alfa" to "prezenty", "Cukiernia" to FOOD), saved.expenses.values.associate { it.merchant to it.categoryId })
        assertEquals("Barka has another payment now", 2, saved.toReview.size)
    }

    /** What a User sees as "Accept N" is exactly what is saved, and a decision of the other User is never lost. */
    @Test
    fun `two phones end up with the same, whatever one accepts while the other one decides`() {
        val shops = listOf("Alfa", "Barka", "Cukiernia", "Dywany", "Euforia", "Shopee", "Allegro", "Zalando", "KINO MUZA", "KINO BAR")
        model.knows("alfa" to "Leki", "barka" to "Hobby", "cukiernia" to "Restauracje", "zalando" to "Ubrania i obuwie", "kino" to "Wyjścia", "euforia" to "Odsetki", services = setOf("shopee"), own = setOf("dywany"))
        var accepts = 0
        repeat(600) { seed ->
            val random = Random(seed)
            val payments = List(14) {
                bankTransaction(
                    listOf("20.00", "50.00", "80.00").random(random), shops.random(random), if (random.nextInt(4) == 0) Direction.In else Direction.Out,
                    day = TODAY.minusDays(random.nextLong(2, 9)), otherAccount = listOf(null, null, "1", "2").random(random),
                )
            }
            val phones = MutableList(2) { ledgerOf(*payments.take(10).toTypedArray(), expense("80.00", TODAY.minusDays(12)).copy(id = "older", version = "older", merchant = "Zalando")) }
            val seen = MutableList(2) { emptyList<Suggestion>() }
            val sellers = listOf("Alfa", "Barka", "Fabryka")
            var now = NOON

            fun Ledger.change(index: Int, user: String): Ledger = when (random.nextInt(10)) {
                0 -> findReviews().joint.randomOrNull(random)?.let { review ->
                    val category = if (review.direction == Direction.In) "odsetki" else "prezenty"
                    val decision = if (random.nextInt(3) == 0) Decision.OwnTransfer else if (review.direction == Direction.In) Decision.Income else Decision.Expense
                    decide(review.bankTransactions.first(), jointDecision(review.bankTransactions.first(), decision, category, review.name, null, user, now), now, alike = review.bankTransactions.drop(1), names = review.names)
                } ?: Ledger()
                1 -> toReview.values.randomOrNull(random)?.let { dismiss(it, user, now) } ?: Ledger()
                2 -> findReviews().joint.filter { it.direction == Direction.Out && it.merchant == null }.randomOrNull(random)?.let { askAbout(it.names, null, user, now) } ?: Ledger()
                3 -> merchantNamed("Alfa")?.let { takeNameOut("Alfa", user, now) } ?: Ledger()
                4 -> merchantNamed("Barka")?.let { editMerchant(it, "Barka", "wakacje-i-podroze", false, user, now) } ?: Ledger()
                5 -> ledgerWith(listOf(payments.random(random)).filter { it.id !in bankTransactions })
                6 -> toReview.values.filter { it.direction == Direction.Out && it.id !in orders }.randomOrNull(random)?.let { payment ->
                    val got = sellers.shuffled(random).take(random.nextInt(1, 3))
                    val amounts = divide(payment.amount, got.map { BigDecimal.ONE })
                    ledgerWith(listOf(order(payment, *got.zip(amounts) { name, amount -> seller(name, "$amount", item("Leki od $name", "$amount")) }.toTypedArray(), at = now)))
                } ?: Ledger()
                else -> {
                    // Sometimes what the User sees is older than the Ledger.
                    if (seen[index].isEmpty() || random.nextInt(3) > 0) seen[index] = suggestions()
                    val current = findSuggestions(answered())
                    val accepted = seen[index].filter { it.isSure && current[it.id] == it && random.nextBoolean() }
                    val changes = accept(accepted, answers, user, now)
                    val saved = changes.datedVersions.map { it.id }
                    val settled = accepted.flatMap { it.waiting.bankTransactions }.filter { sellersSharing(it).isEmpty() }
                    assertEquals("$seed", settled.map { it.id }.sorted(), saved.sorted())
                    if (accepted.isNotEmpty()) assertTrue("$seed", received(changes).toReview.keys.none { it in saved })
                    accepts += accepted.size
                    changes
                }
            }
            repeat(12) {
                now = now.plusMillis(random.nextLong(3))
                val index = random.nextInt(2)
                phones[index] = phones[index].received(phones[index].change(index, listOf("Anna", "Ben")[index]))
                if (random.nextInt(6) == 0) phones[index] = phones[index].received(phones[1 - index])
            }
            phones[0] = phones[0].received(phones[1])
            phones[1] = phones[1].received(phones[0])
            phones[0] = phones[0].received(phones[1])

            assertEquals("$seed", phones[0], phones[1])
            val ledger = phones[0]
            assertEquals("$seed: nothing counts twice", ledger.transactions.size, ledger.transactions.distinctBy { it.id }.size)
            for (id in ledger.bankTransactions.keys) {
                val decisions = ledger.datedVersions.filter { it.id == id && it.savedBy != BESAVE }
                val last = decisions.maxWithOrNull(latestLast) ?: continue
                assertEquals("$seed", last, ledger.datedVersions.filter { it.id == id }.maxWith(latestLast))
            }
        }
        assertTrue("$accepts", accepts > 1_000)
    }

    /** Two ways to find the same, because looking at one name at a time takes too long for a whole year. */
    @Test
    fun `finds the same similar names as a Review does`() {
        val ledger = listOf("ZABKA Z1", "Kino Muza", "Sklep u Ani").fold(ledgerOf()) { all, name -> all + all.addMerchant(listOf(name), name, FOOD, "Anna", NOON) }
            .let { it + it.takeNameOut("Sklep u Ani", "Anna", NOON) }
        val names = listOf("ŻABKA POLSKA", "MUZA", "Bar Muza", "PAYU*KINO", "SKLEP 12", "Orlen", "12 34", "")
        for (name in names) {
            assertEquals(name, ledger.similarMerchants(name).isNotEmpty(), ledger.namesInDoubt(listOf(name), emptyList()).isNotEmpty())
        }
    }

    /** An Expense at Zalando for each amount, so many days ago. */
    private fun shopping(vararg amounts: Pair<String, Int>): Pair<Ledger, List<Expense>> {
        val shop = ledgerOf().let { it + it.addMerchant(listOf("Zalando"), "Zalando", "ubrania-i-obuwie", "Anna", NOON) }
        val expenses = amounts.map { (amount, days) -> expense(amount, TODAY.minusDays(days.toLong())).copy(merchant = "Zalando", merchantId = shop.merchantNamed("Zalando")!!.id) }
        return shop + ledgerWith(expenses) to expenses
    }

    private fun order(payment: BankTransaction, vararg sellers: Seller, at: Instant = NOON) =
        Order(payment.id, newId(), null, payment.addedAt, sellers.asList(), refundOf = null, setOf(newId()), BESAVE, at)

    private fun seller(name: String, amount: String, vararg items: Item) = Seller(name, amount.toBigDecimal(), items.asList())

    private fun item(name: String, amount: String? = null) = Item(name, amountPLN = amount?.toBigDecimal())

    private fun Ledger.received(versions: Ledger) = (this + versions).let { it + ledgerWith(it.recogniseWaiting()) }

    /** What the model says about all that waits. */
    private fun Ledger.answered(): Answers = runBlocking {
        for (questions in findWaiting().map(::questionsFor)) while (!questions.areIn(answers)) answers = answers.withNext(questions, model)!!
        answers
    }

    private fun Ledger.suggestions() = findSuggestions(answered()).values.toList()
}
