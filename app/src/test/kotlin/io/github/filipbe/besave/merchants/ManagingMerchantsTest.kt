package io.github.filipbe.besave.merchants

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.importing.recogniseWaiting
import io.github.filipbe.besave.banks.reviewing.OwnTransferDraft
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.banks.reviewing.newOwnTransfer
import io.github.filipbe.besave.banks.reviewing.questionAbout
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.categories.retireCategory
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.income
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerFrom
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.manualentry.deleteExpense
import io.github.filipbe.besave.transactions.manualentry.toDraft
import io.github.filipbe.besave.transactions.otherSideOf
import java.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ManagingMerchantsTest {
    @get:Rule
    val folder = TemporaryFolder()

    // ---- Similar names

    // @id:merchants/managing-merchants/joins-a-similar-name
    @Test
    fun `gives a new name to the Merchant that the User recognised`() {
        val payments = listOf("10.00", "20.00").map { bankTransaction(it, "ZABKA POLSKA") }
        val before = ledgerOf().paidTo("Żabka", "zakupy-spozywcze") + ledgerWith(payments)
        val merchant = before.similarMerchants("ZABKA POLSKA").single()
        assertEquals("Żabka", merchant.name)

        val review = before.findReviews().joint.single()
        val joined = before.decided(review.bankTransactions[0], paid("Żabka", "zakupy-spozywcze").copy(merchantId = merchant.id), alike = review.bankTransactions)

        assertTrue(joined.toReview.isEmpty())
        for (payment in payments) assertEquals("Żabka" to "zakupy-spozywcze", joined.at(payment.id))
        assertEquals(listOf("ZABKA POLSKA", "Żabka"), joined.namesOf(merchant).sorted())
        assertEquals("Żabka" to "zakupy-spozywcze", joined.next("Zabka Polska"))
    }

    // @id:merchants/managing-merchants/joins-a-similar-name
    @Test
    fun `gives the name for good, even if the Category is for only this one`() {
        val payments = listOf("10.00", "20.00").map { bankTransaction(it, "ZABKA POLSKA") }
        val before = ledgerOf().paidTo("Zabka", "zakupy-spozywcze") + ledgerWith(payments)
        val merchant = before.called("Zabka")

        val agreed = paid("Zabka", "prezenty").copy(merchantId = merchant.id)
        val question = before.questionAbout(payments[0], agreed, NOON)!!
        assertEquals(listOf("Zabka", "Prezenty", null), listOf(question.name, question.category?.name, question.merchant))
        val joined = before.decided(payments[0], agreed, onlyThis = true).let { it + ledgerWith(it.recogniseWaiting()) }
        assertEquals("Zabka" to "prezenty", joined.at(payments[0].id))
        assertEquals("Zabka" to "zakupy-spozywcze", joined.at(payments[1].id))
        assertEquals("Zabka" to "zakupy-spozywcze", joined.next("ZABKA POLSKA"))
    }

    // @id:merchants/managing-merchants/keeps-a-similar-name-apart
    @Test
    fun `makes a Merchant of a similar name that is someone else, even if it is called the same`() {
        for (name in listOf("Orlen Paczka", "ORLEN")) {
            val before = ledgerOf().paidTo("PKN 7", "paliwo").let { it + it.editMerchant(it.called("PKN 7"), "Orlen", "paliwo", false, "Anna", NOON) }
            val payment = bankTransaction("12.00", name)
            assertEquals(listOf("Orlen"), before.similarMerchants(name).map { it.name })

            val apart = (before + ledgerWith(listOf(payment))).decided(payment, paid(name, "inne"))

            assertFalse(apart.isNewName(name))
            assertEquals(name to "inne", apart.next(name))
            assertEquals("Orlen" to "paliwo", apart.next("PKN 7"))
            assertEquals(2, apart.saved().size)
        }
    }

    @Test
    fun `finds similar names by their words`() {
        val similar = listOf(
            "ZABKA Z1234 K.1" to "Żabka", "LIDL SP. Z O.O." to "Lidl", "JMP S.A. BIEDRONKA" to "Biedronka 77", "ZALANDO SE" to "zalando.pl",
            "BIEDRONKA 12 WARSZAWA" to "BIEDRONKA 345 POZNAN", "Łódzka Piekarnia" to "LODZKA", "McDonald's 7" to "MCDONALDS", "H&M 123" to "h&m",
        )
        for ((one, other) in similar) {
            assertTrue("$one, $other", isSimilarName(one, other))
            assertTrue("$other, $one", isSimilarName(other, one))
        }
        for ((one, other) in listOf("Lidl Sp. z o.o." to "Orlen Sp. z o.o.", "123" to "123", "" to "", "Kino Muza" to "Muzeum", "A 1" to "A 2")) {
            assertFalse("$one, $other", isSimilarName(one, other))
        }
    }

    @Test
    fun `finds Merchants by their names at the banks, and adds no name that is taken`() {
        val payment = bankTransaction("10.00", "JMP 12")
        val ledger = ledgerOf(payment).decided(payment, paid("Biedronka", "zakupy-spozywcze"))
        for (typed in listOf("dronk", "jmp", "JMP 12")) assertEquals(typed, "Biedronka", ledger.findMerchants(typed).single().name)

        val canAdd = mapOf("Lidl" to true, "biedronka " to false, "jmp 12" to false, "JMP" to true, " " to false, "allegro" to false, "Allegro Nowak" to true)
        for ((name, expected) in canAdd) assertEquals(name, expected, ledger.canAddMerchant(name))
        // Once a User has changed a service, a longer name is the service itself, which the search then finds.
        val changed = ledger + ledger.editMerchant(ledger.called("Allegro"), "Targ", null, alwaysAsk = true, "Anna", NOON)
        assertFalse(changed.canAddMerchant("Allegro Nowak"))
        assertEquals("Targ", changed.findMerchants("Allegro Nowak").single().name)
    }

    // ---- Only this one, or from now on

    // @id:merchants/managing-merchants/once-or-from-now-on
    @Test
    fun `asks about another Category, and does the same from now on only if the User says so`() {
        val older = expense("10.00", categoryId = "hobby").copy(merchant = "Decathlon")
        val payment = bankTransaction("10.00", "Decathlon")
        val ledgers = listOf(ledgerOf(older) to older.id, ledgerOf(payment).decided(payment, paid("Decathlon", "hobby")) to payment.id)
        for ((ledger, id) in ledgers) {
            val expense = ledger.expenses.getValue(id)
            val moved = paid("Decathlon", "prezenty")
            val question = ledger.questionAbout(expense, moved, NOON)!!
            assertEquals(listOf("Decathlon", "Prezenty", null), listOf(question.name, question.category?.name, question.merchant))

            for ((onlyThis, category) in listOf(true to "hobby", false to "prezenty")) {
                val after = ledger.decided(expense, moved, onlyThis = onlyThis)
                assertEquals("prezenty", after.expenses.getValue(id).categoryId)
                assertEquals("Decathlon" to category, after.next("DECATHLON"))
            }
        }
    }

    // @id:merchants/managing-merchants/picks-another
    @Test
    fun `asks about another Merchant, and gives it the name only from now on`() {
        val payment = bankTransaction("10.00", "JAN KOWALSKI")
        val alone = ledgerOf(payment).decided(payment, paid("JAN KOWALSKI", "inne"))
        val older = ledgerOf(payment, paid("JAN KOWALSKI", "inne").copy(id = payment.id, addedAt = payment.addedAt))
        // Both for a Merchant that the User adds, and for one that is known.
        for (ledger in listOf(alone, older, alone.paidTo("Warzywniak", "zakupy-spozywcze"))) {
            val expense = ledger.expenses.getValue(payment.id)
            val moved = paid("Warzywniak", "zakupy-spozywcze")
            val question = ledger.questionAbout(expense, moved, NOON)!!
            assertEquals(listOf("JAN KOWALSKI", "Warzywniak"), listOf(question.name, question.merchant))

            val once = ledger.decided(expense, moved, onlyThis = true)
            assertEquals("Warzywniak" to "zakupy-spozywcze", once.at(payment.id))
            assertEquals("JAN KOWALSKI" to "inne", once.next("JAN KOWALSKI"))
            assertEquals("JAN KOWALSKI" to "inne", (once + once.deleteExpense(once.expenses.getValue(payment.id), "Anna", NOON)).next("JAN KOWALSKI"))
            // A later Category of that Expense says nothing about whom the name belongs to.
            val again = once.decided(once.expenses.getValue(payment.id), paid("Warzywniak", "hobby"))
            assertEquals("JAN KOWALSKI" to "inne", again.next("JAN KOWALSKI"))
            assertEquals("Warzywniak" to "hobby", again.next("Warzywniak"))

            val fromNowOn = ledger.decided(expense, moved)
            assertEquals("Warzywniak" to "zakupy-spozywcze", fromNowOn.next("JAN KOWALSKI"))
        }
    }

    @Test
    fun `asks nothing if BeSave would have decided the same, or did not know`() {
        val payment = bankTransaction("10.00", "Decathlon")
        val ledger = ledgerOf(payment)
        assertNull(ledger.questionAbout(payment, paid("Decathlon", "hobby"), NOON))
        val decided = ledger.decided(payment, paid("Decathlon", "hobby"))

        assertNull(decided.questionAbout(null, paid("Decathlon", "hobby"), NOON))
        assertNotNull(decided.questionAbout(null, paid("Decathlon", "prezenty"), NOON))
        assertNull(decided.questionAbout(null, paid("Allegro", "prezenty"), NOON))
    }

    @Test
    fun `learns nothing from an edit that corrects only an amount`() {
        val payment = bankTransaction("10.00", "Decathlon")
        val once = ledgerOf(payment).decided(payment, paid("Decathlon", "hobby"))
            .let { it.decided(it.expenses.getValue(payment.id), paid("Decathlon", "prezenty"), onlyThis = true) }
        val corrected = once.decided(once.expenses.getValue(payment.id), paid("Decathlon", "prezenty").copy(amountPLN = "9.00".toBigDecimal()))
        assertEquals("Decathlon" to "hobby", corrected.next("Decathlon"))
        assertEquals("9.00", corrected.expenses.getValue(payment.id).amountPLN.toString())

        // Nor from one of an older Expense, whose name has no Merchant yet.
        val (first, last) = listOf(NOON.minusSeconds(9), NOON.minusSeconds(5)).zip(listOf("hobby", "prezenty"))
            .map { (time, category) -> expense("10.00", categoryId = category, savedAt = time).copy(merchant = "Empik") }
        val older = ledgerOf(first, last)
        assertEquals("prezenty", older.decided(first, first.copy(amountPLN = "9.00".toBigDecimal())).next("Empik")?.second)
    }

    @Test
    fun `asks the same about a Payer and an Own Transfer, and still knows them after only one`() {
        val before = NOON.minusSeconds(9)
        val salary = bankTransaction("5000.00", "Pracodawca", Direction.In)
        val exchange = bankTransaction("100.00", "Kantor")
        val ledger = ledgerOf(salary, exchange)
            .decided(salary, income("5000.00", payer = "Pracodawca"), before)
            .decided(exchange, ownTransfer(), before)

        val bonus = income("5000.00", categoryId = "inne-przychody", payer = "Pracodawca")
        val fee = paid("Kantor", "inne")
        assertEquals("Pracodawca", ledger.questionAbout(ledger.incomes.getValue(salary.id), bonus, NOON)?.name)
        assertEquals("Kantor", ledger.questionAbout(ledger.ownTransfers.getValue(exchange.id), fee, NOON)?.name)

        val once = ledger.decided(ledger.incomes.getValue(salary.id), bonus, onlyThis = true)
            .let { it.decided(it.ownTransfers.getValue(exchange.id), fee, onlyThis = true) }
        assertEquals("wynagrodzenie", (once.recognised("Pracodawca", Direction.In) as Income).categoryId)
        assertTrue(once.recognised("Kantor") is OwnTransfer)

        val fromNowOn = ledger.decided(ledger.incomes.getValue(salary.id), bonus)
            .let { it.decided(it.ownTransfers.getValue(exchange.id), fee) }
        assertEquals("inne-przychody", (fromNowOn.recognised("Pracodawca", Direction.In) as Income).categoryId)
        assertEquals("Kantor" to "inne", fromNowOn.next("Kantor"))

        val asTransfer = fromNowOn.expenses.getValue(exchange.id)
        assertEquals(null, fromNowOn.questionAbout(asTransfer, ownTransfer(), NOON)!!.category)
        assertEquals("Kantor" to "inne", fromNowOn.decided(asTransfer, ownTransfer(), NOON.plusSeconds(1), onlyThis = true).next("Kantor"))
        assertTrue(fromNowOn.decided(asTransfer, ownTransfer(), NOON.plusSeconds(1)).recognised("Kantor") is OwnTransfer)
    }

    @Test
    fun `gives the name of an Own Transfer to a known Merchant only from now on`() {
        val payment = bankTransaction("100.00", "Kantor")
        val ledger = ledgerOf(payment).paidTo("Warzywniak", "zakupy-spozywcze").decided(payment, ownTransfer(), NOON.minusSeconds(9))
        val before = ledger.ownTransfers.getValue(payment.id)
        val moved = paid("Warzywniak", "zakupy-spozywcze").copy(merchantId = ledger.called("Warzywniak").id)
        val question = ledger.questionAbout(before, moved, NOON)!!
        assertEquals(listOf("Kantor", "Warzywniak"), listOf(question.name, question.merchant))

        val once = ledger.decided(before, moved, onlyThis = true)
        assertTrue(once.isNewName("Kantor"))
        assertTrue(once.recognised("Kantor") is OwnTransfer)
        assertEquals("Warzywniak" to "zakupy-spozywcze", ledger.decided(before, moved).next("Kantor"))
    }

    @Test
    fun `tells two Merchants apart that are called the same`() {
        val payment = bankTransaction("10.00", "Orlen")
        val before = ledgerOf(payment).paidTo("PKN 7", "paliwo").let { it + it.editMerchant(it.called("PKN 7"), "Orlen", "paliwo", false, "Anna", NOON) }
        val known = before.called("Orlen")
        val apart = before.decided(payment, paid("Orlen", "paliwo"))
        val moved = paid("Orlen", "paliwo").copy(merchantId = known.id)

        val joined = apart.decided(apart.expenses.getValue(payment.id), moved, NOON.plusSeconds(1))
        assertEquals(listOf(known.id, known.id), listOf(joined.merchantOf(joined.expenses.getValue(payment.id)), joined.merchantNamed("Orlen")).map { it?.id })
    }

    @Test
    fun `learns nothing from a new Merchant that is decided for only one payment`() {
        val payment = bankTransaction("10.00", "Decathlon")
        val once = ledgerOf(payment).decided(payment, paid("Decathlon", "hobby"), onlyThis = true)

        assertEquals("hobby", once.expenses.getValue(payment.id).categoryId)
        assertNull(once.recognised("Decathlon"))
        assertTrue(once.saved().isEmpty())
        // Not even if it is corrected later.
        assertNull(once.decided(once.expenses.getValue(payment.id), paid("Decathlon", "ubrania-i-obuwie")).recognised("Decathlon"))
    }

    // ---- The list of Merchants

    // @id:merchants/managing-merchants/renames
    @Test
    fun `renames a Merchant, also in Expenses from before there were any`() {
        val payment = bankTransaction("10.00", "JMP S.A. BIEDRONKA")
        val new = ledgerOf(payment).decided(payment, paid("JMP S.A. BIEDRONKA", "zakupy-spozywcze"))
        val older = ledgerOf(payment, paid("JMP S.A. BIEDRONKA", "zakupy-spozywcze").copy(id = payment.id, addedAt = payment.addedAt))
        val corrected = ledgerOf(payment, paid("JMP", "zakupy-spozywcze").copy(id = payment.id, addedAt = payment.addedAt))

        for (ledger in listOf(new, older, corrected)) {
            val merchant = ledger.merchantNamed("JMP S.A. BIEDRONKA")!!
            val renamed = ledger + ledger.editMerchant(merchant, "Biedronka", merchant.categoryId, false, "Anna", NOON)

            assertEquals("Biedronka" to "zakupy-spozywcze", renamed.at(payment.id))
            assertEquals("Biedronka" to "zakupy-spozywcze", renamed.next("JMP S.A. BIEDRONKA"))
            assertEquals(listOf("Biedronka"), renamed.saved().map { it.name })
        }
    }

    // @id:merchants/managing-merchants/joins-by-hand
    @Test
    fun `joins two Merchants, also those that nobody has saved yet`() {
        val names = mapOf("Lidl" to "zakupy-spozywcze", "LIDL SP. Z O.O." to "inne")
        val older = ledgerOf(*names.map { (name, category) -> expense("10.00", categoryId = category).copy(merchant = name) }.toTypedArray())
        val new = names.entries.fold(ledgerOf()) { ledger, (name, category) -> ledger.paidTo(name, category) }
        for (ledger in listOf(older, new)) {
            val joined = ledger + ledger.joinMerchants(ledger.called("LIDL SP. Z O.O."), ledger.called("Lidl"), "Anna", NOON)

            assertEquals("Lidl" to "zakupy-spozywcze", joined.next("LIDL SP. Z O.O."))
            assertEquals(setOf("Lidl" to "zakupy-spozywcze", "Lidl" to "inne"), joined.expenses.keys.map { joined.at(it) }.toSet())
            assertEquals(listOf("Lidl"), joined.sortedMerchants().filterNot { it.alwaysAsk }.map { it.name })
            assertEquals(names.keys, joined.namesOf(joined.called("Lidl")).toSet())
        }
    }

    // @id:merchants/managing-merchants/takes-a-name-out
    @Test
    fun `forgets a name that was taken out`() {
        val older = expense("10.00", categoryId = "inne").copy(merchant = "ORLEN PACZKA")
        val ledger = ledgerOf(older).paidTo("Orlen", "paliwo")
        val joined = ledger + ledger.joinMerchants(ledger.called("ORLEN PACZKA"), ledger.called("Orlen"), "Anna", NOON)
        assertEquals("Orlen" to "paliwo", joined.next("Orlen Paczka"))

        val out = joined + joined.takeNameOut("ORLEN PACZKA", "Anna", NOON)

        assertNull(out.recognised("ORLEN PACZKA"))
        assertTrue(out.isNewName("ORLEN PACZKA"))
        assertEquals("Orlen" to "paliwo", out.next("Orlen"))
        // It can be decided again, as another Merchant or as an Own Transfer.
        val payment = bankTransaction("10.00", "ORLEN PACZKA")
        val waiting = out + ledgerWith(listOf(payment))
        val later = NOON.plusSeconds(1)
        assertEquals("ORLEN PACZKA" to "prezenty", waiting.decided(payment, paid("ORLEN PACZKA", "prezenty"), later).next("Orlen Paczka"))
        assertTrue(waiting.decided(payment, ownTransfer(), later).recognised("Orlen Paczka") is OwnTransfer)
    }

    @Test
    fun `makes another Merchant of a name that began one and was taken out of it`() {
        val ledger = ledgerOf().paidTo("Orlen", "paliwo")
        val first = ledger.called("Orlen")
        val out = (ledger + ledger.takeNameOut("Orlen", "Anna", NOON)).paidTo("Orlen", "inne", NOON.plusSeconds(1))

        assertEquals("Orlen" to "inne", out.next("Orlen"))
        assertEquals("paliwo", out.merchant(first.id)?.categoryId)
        assertEquals(2, out.saved().size)
    }

    // ---- Always ask me

    // @id:merchants/managing-merchants/always-asks
    @Test
    fun `asks about each payment to a Merchant that always asks`() {
        val ledger = ledgerOf().paidTo("Empik", "hobby")
        val asking = ledger + ledger.editMerchant(ledger.called("Empik"), "Empik", "hobby", alwaysAsk = true, "Anna", NOON)
        val payments = listOf("10.00", "20.00").map { bankTransaction(it, "Empik") }
        for (payment in payments) assertNull(asking.recognise(payment))
        val waiting = asking + ledgerWith(payments)

        val expected = mapOf("Empik" to "Empik", "Sklep z nutami" to "Sklep z nutami")
        for ((typed, merchant) in expected) {
            val decided = waiting.decided(payments[0], paid(typed, "prezenty"))
            assertEquals(merchant to "prezenty", decided.at(payments[0].id))
            assertEquals(setOf(payments[1].id), decided.toReview.keys)
            assertNull(decided.recognised("Empik"))
            // Switched off, it still knows nothing from then.
            val off = decided + decided.editMerchant(decided.called("Empik"), "Empik", null, alwaysAsk = false, "Anna", NOON)
            assertNull(off.recognised("Empik"))
        }
    }

    // @id:merchants/managing-merchants/known-services-always-ask
    @Test
    fun `always asks about Allegro from the start, until a User says otherwise`() {
        val payment = bankTransaction("10.00", "ALLEGRO SP. Z O.O.")
        val ledger = ledgerOf(payment)
        assertNull(ledger.recognise(payment))
        val allegro = ledger.sortedMerchants().single { it.name == "Allegro" }
        assertTrue(allegro.alwaysAsk)
        assertTrue("ALLEGRO SP. Z O.O." in ledger.namesOf(allegro))

        val switchedOff = ledger + ledger.editMerchant(allegro, "Allegro", "hobby", alwaysAsk = false, "Anna", NOON)
        assertEquals("Allegro" to "hobby", switchedOff.next("PAYU*ALLEGRO"))
        // The letters of a service can be in the name of someone else.
        val taken = ledger + ledger.takeNameOut("ALLEGRO SP. Z O.O.", "Anna", NOON)
        assertTrue(taken.isNewName("Allegro sp. z o.o."))
        assertTrue(taken.alwaysAsks("Allegro"))
    }

    @Test
    fun `keeps showing the longer names of a Payment Service that nobody has changed`() {
        val names = listOf("PAYU*KINO MUZA", "PAYU*KSIEGARNIA", "PAYUREK JAN", "PAYU*TEATR")
        val payments = names.map { bankTransaction("10.00", it) }
        val start = payments.dropLast(1).zip(names).fold(ledgerOf(*payments.toTypedArray())) { ledger, (payment, name) ->
            ledger.decided(payment, paid(name, "wyjscia"))
        }.paidTo("Sklep", "inne")
        val payU = start.called("PayU")
        val touched = listOf(
            start + start.takeNameOut("PAYUREK JAN", "Anna", NOON),
            start + start.giveName("Pay U", payU.id, "Anna", NOON) + start.saved(payU),
            start + start.joinMerchants(start.called("Sklep"), payU, "Anna", NOON),
        )
        for (ledger in touched) {
            val reviewed = ledger.decided(payments.last(), paid(names.last(), "wyjscia"))
            assertEquals(names, payments.map { reviewed.at(it.id).first })
            val before = reviewed.expenses.getValue(payments.last().id)
            assertEquals(names.last(), reviewed.toDraft(before).merchant)
        }
        // What was joined with it, or given to it, has no longer name of its own.
        val joined = touched.last()
        assertEquals(setOf("PayU"), joined.expenses.keys.map { joined.at(it).first }.toSet() - names.toSet())

        val renamed = touched.first().let { it + it.editMerchant(it.called("PayU"), "Płatności", null, alwaysAsk = true, "Anna", NOON) }
        assertEquals(listOf("Płatności", "Płatności", "PAYUREK JAN"), payments.dropLast(1).map { renamed.at(it.id).first })
    }

    @Test
    fun `leaves a Merchant whose Category is retired to a Review`() {
        val ledger = ledgerOf().paidTo("MPK", "bilety")
        val retired = ledger + ledger.retireCategory(ledger.categories.getValue("bilety"), "Anna", NOON)

        assertNull(retired.recognised("MPK"))
    }

    // ---- Before there were Merchants

    // @id:merchants/managing-merchants/older-expenses
    @Test
    fun `repeats the last decision from a Ledger of the earlier version`() {
        val payment = bankTransaction("30.00", "Rossmann")
        val json = """{"formatVersion":3,
            "expenses":[{"id":"${payment.id}","version":"v2","replaces":"${payment.version}","addedAt":"${payment.addedAt}","amountPLN":30.00,
                "date":"2026-11-30","categoryId":"kosmetyki","merchant":"Rossmann","note":"","savedBy":"Anna","savedAt":"2026-12-24T12:00:00Z","deleted":false}],
            "incomes":[{"id":"i1","version":"v1","replaces":null,"addedAt":"2026-12-01T12:00:00Z","amountPLN":5000.00,
                "date":"2026-11-30","categoryId":"wynagrodzenie","payer":"Pracodawca","note":"","savedBy":"Anna","savedAt":"2026-12-24T12:00:00Z","deleted":false}],
            "ownTransfers":[{"id":"o1","version":"v1","replaces":null,"addedAt":"2026-12-01T12:00:00Z","amountPLN":100.00,
                "date":"2026-11-30","direction":"Out","otherSide":"Kantor","savedBy":"Anna","savedAt":"2026-12-24T12:00:00Z","deleted":false}]}"""
        val ledger = ledgerOf(payment) + ledgerFrom(json)

        assertEquals("Rossmann" to "kosmetyki", ledger.next("ROSSMANN"))
        assertEquals("wynagrodzenie", (ledger.recognised("Pracodawca", Direction.In) as Income).categoryId)
        assertTrue(ledger.recognised("Kantor") is OwnTransfer)
        assertEquals("Rossmann", ledger.sortedMerchants().single { !it.alwaysAsk }.name)
        assertTrue(ledger.saved().isEmpty())
    }

    // @id:merchants/managing-merchants/renames
    @Test
    fun `takes older bank names that the User corrected to one name for one Merchant`() {
        val payments = listOf("JMP S.A. 1", "JMP S.A. 2").map { bankTransaction("10.00", it) }
        val imported = payments.map { paid("Biedronka", "zakupy-spozywcze").copy(id = it.id, addedAt = it.addedAt) }
        val byHand = expense("5.00", categoryId = "zakupy-spozywcze").copy(merchant = "biedronka")
        val start = ledgerOf(*payments.toTypedArray(), *imported.toTypedArray(), byHand)
        assertEquals(1, start.sortedMerchants().count { !it.alwaysAsk })
        start.showWhatTheyCountFor()

        val renamed = start + start.editMerchant(start.merchantNamed("JMP S.A. 1")!!, "Targ", "zakupy-spozywcze", false, "Anna", NOON)
        renamed.showWhatTheyCountFor()
        for (id in renamed.expenses.keys) assertEquals("Targ" to "zakupy-spozywcze", renamed.at(id))
        for (name in listOf("JMP S.A. 1", "JMP S.A. 2", "Biedronka")) assertEquals("Targ" to "zakupy-spozywcze", renamed.next(name))

        // Another Category is no move to another Merchant.
        val before = renamed.expenses.getValue(payments[0].id)
        assertNull(renamed.questionAbout(before, paid(renamed.otherSideOf(before), "inne"), NOON)!!.merchant)
    }

    @Test
    fun `keeps an older Expense at the Merchant that it shows, wherever the bank's name goes`() {
        val payments = listOf("10.00", "20.00").map { bankTransaction(it, "JAN KOWALSKI") }
        val (barber, greengrocer) = listOf("Fryzjer" to "kosmetyki", "Warzywniak" to "zakupy-spozywcze").mapIndexed { index, (merchant, category) ->
            expense("10.00", categoryId = category, id = payments[index].id, savedAt = NOON.minusSeconds(9L - index)).copy(merchant = merchant)
        }
        val start = ledgerOf(*payments.toTypedArray(), barber, greengrocer)
        assertEquals("Warzywniak" to "zakupy-spozywcze", start.next("JAN KOWALSKI"))

        val renamed = start + start.editMerchant(start.called("Warzywniak"), "Zieleniak", "zakupy-spozywcze", false, "Anna", NOON)
        val joined = renamed + renamed.joinMerchants(renamed.called("Zieleniak"), renamed.called("Fryzjer"), "Anna", NOON)
        val out = renamed + renamed.takeNameOut("JAN KOWALSKI", "Anna", NOON)
        for ((ledger, shown) in listOf(start to "Warzywniak", renamed to "Zieleniak", joined to "Fryzjer", out to "Zieleniak")) {
            assertEquals(listOf("Fryzjer", shown), listOf(barber, greengrocer).map { ledger.at(it.id).first })
            ledger.showWhatTheyCountFor()
        }
    }

    @Test
    fun `makes one Merchant of what two Users saved about older ones while offline`() {
        val payment = bankTransaction("10.00", "JMP S.A. 1")
        val imported = paid("Biedronka", "inne").copy(id = payment.id, addedAt = payment.addedAt)
        val byHand = expense("5.00", categoryId = "inne").copy(merchant = "Biedronka")

        offline(
            ledgerOf(payment, imported, byHand),
            { editMerchant(merchantNamed("JMP S.A. 1")!!, "Biedronka centrum", "inne", false, "Anna", it) },
            { decide(byHand, paid("Biedronka", "zakupy-spozywcze"), it) },
        ) { ledger, latest ->
            assertEquals(1, ledger.sortedMerchants().count { !it.alwaysAsk })
            assertEquals(listOf("inne", "zakupy-spozywcze")[latest], ledger.next("JMP S.A. 1")?.second)
            ledger.showWhatTheyCountFor()
        }
    }

    // ---- Two Users offline

    // @id:merchants/managing-merchants/same-new-name-offline
    @Test
    fun `makes one Merchant when two Users decide about the same new name while offline`() {
        val payment = bankTransaction("45.00", "Kino Muza")
        offline(ledgerOf(payment), { decide(payment, paid("Kino Muza", "wyjscia"), it) }, { decide(payment, paid("KINO MUZA", "hobby"), it) }) { ledger, latest ->
            val category = listOf("wyjscia", "hobby")[latest]
            assertEquals(1, ledger.saved().size)
            assertEquals(category, ledger.expenses.getValue(payment.id).categoryId)
            assertEquals(category, ledger.next("Kino Muza")?.second)
        }
    }

    // @id:merchants/managing-merchants/joined-by-two-users
    @Test
    fun `keeps the names that two Users joined while offline`() {
        val (one, other) = listOf("ZABKA Z1", "ZABKA Z2").map { bankTransaction("10.00", it) }
        val start = ledgerOf(one, other).paidTo("Żabka", "zakupy-spozywcze")
        val zabka = start.called("Żabka")
        fun join(payment: BankTransaction): Ledger.(Instant) -> Ledger = { decide(payment, paid("Żabka", "zakupy-spozywcze").copy(merchantId = zabka.id), it) }

        offline(start, join(one), join(other)) { ledger, _ ->
            assertEquals(setOf("Żabka", "ZABKA Z1", "ZABKA Z2"), ledger.namesOf(ledger.called("Żabka")).toSet())
            for (name in listOf("ZABKA Z1", "ZABKA Z2")) assertEquals("Żabka" to "zakupy-spozywcze", ledger.next(name))
        }
    }

    @Test
    fun `leaves out the join that closes a circle`() {
        val start = listOf("A", "B", "C").fold(ledgerOf()) { ledger, name -> ledger.paidTo("Sklep $name", "inne") }
        fun join(name: String, with: String): Ledger.(Instant) -> Ledger = { joinMerchants(called("Sklep $name"), called("Sklep $with"), "Anna", it) }

        offline(start, join("A", "B"), join("B", "A")) { ledger, latest ->
            val stays = listOf("Sklep A", "Sklep B")[latest]
            for (name in listOf("Sklep A", "Sklep B")) assertEquals(stays, ledger.next(name)?.first)
            assertEquals(setOf(stays, "Sklep C"), ledger.sortedMerchants().filterNot { it.alwaysAsk }.map { it.name }.toSet())
            // The one that stays can be joined and changed like any other.
            val renamed = ledger + ledger.editMerchant(ledger.called(stays), "Sklep", "hobby", false, "Anna", NOON.plusSeconds(9))
            for (name in listOf("Sklep A", "Sklep B")) assertEquals("Sklep" to "hobby", renamed.next(name))
            val joined = ledger + ledger.joinMerchants(ledger.called(stays), ledger.called("Sklep C"), "Anna", NOON.plusSeconds(9))
            for (name in listOf("Sklep A", "Sklep B")) assertEquals("Sklep C", joined.next(name)?.first)
        }
        val aToB = start + start.(join("A", "B"))(NOON)
        offline(aToB, join("B", "C"), { joinMerchants(called("Sklep C"), called("Sklep B"), "Ben", it) }) { ledger, _ ->
            assertEquals(1, listOf("Sklep A", "Sklep B", "Sklep C").map { ledger.next(it) }.toSet().size)
        }
    }

    @Test
    fun `keeps a name out that one User took out while the other changed its Merchant`() {
        val start = ledgerOf().paidTo("Orlen", "paliwo").let { it + it.giveName("ORLEN PACZKA", it.called("Orlen").id, "Anna", NOON) }
        val payment = start.expenses.values.single()

        offline(start, { takeNameOut("ORLEN PACZKA", "Anna", it) }, { decide(payment, paid("Orlen", "wakacje-i-podroze"), it) }) { ledger, _ ->
            assertTrue(ledger.isNewName("ORLEN PACZKA"))
            assertEquals("Orlen" to "wakacje-i-podroze", ledger.next("Orlen"))
        }
    }

    @Test
    fun `lets the later one win when a name is taken out and given away`() {
        val start = ledgerOf().paidTo("Orlen", "paliwo").paidTo("Paczki", "inne")
            .let { it + it.giveName("ORLEN PACZKA", it.called("Orlen").id, "Anna", NOON) }

        offline(start, { takeNameOut("ORLEN PACZKA", "Anna", it) }, { giveName("ORLEN PACZKA", called("Paczki").id, "Ben", it) }) { ledger, latest ->
            assertEquals(listOf(null, "Paczki")[latest], ledger.merchantNamed("Orlen Paczka")?.name)
        }
    }

    @Test
    fun `does not undo a decision about an older Merchant by saving what was known before`() {
        val older = expense("10.00", categoryId = "hobby").copy(merchant = "Decathlon")
        val other = expense("20.00", categoryId = "hobby").copy(merchant = "Decathlon")
        val start = ledgerOf(older, other)

        // Whoever is first, the User who says "from now on" is the only one to say anything about the next ones.
        offline(start, { decide(older, paid("Decathlon", "prezenty"), it) }, { decide(other, paid("Decathlon", "ubrania-i-obuwie"), it, onlyThis = true) }) { ledger, _ ->
            assertEquals("Decathlon" to "prezenty", ledger.next("Decathlon"))
            assertEquals("ubrania-i-obuwie", ledger.expenses.getValue(other.id).categoryId)
        }
        // Another Category for its Merchant does not give a name back.
        offline(start, { decide(older, paid("Decathlon", "prezenty"), it) }, { takeNameOut("Decathlon", "Ben", it) }) { ledger, _ ->
            assertNull(ledger.next("Decathlon"))
        }
    }

    // ---- What Users do

    /**
     * Each of two Users changes [start] on a phone without a connection, either one later than the other, and then they
     * sync, whoever is first. [check] gets what each phone has then, and which of the two changes was the later one.
     */
    private fun offline(
        start: Ledger,
        mine: Ledger.(Instant) -> Ledger,
        theirs: Ledger.(Instant) -> Ledger,
        check: (Ledger, latest: Int) -> Unit,
    ) = runTest {
        for (latest in listOf(0, 1)) for (first in listOf(0, 1)) {
            val remote = LocalFolder(folder.newFolder())
            val phones = List(2) { PhoneLedger(folder.newFolder()) }
            phones[0].add(start)
            for (phone in phones) sync(phone, remote)

            listOf(mine, theirs).forEachIndexed { index, change ->
                phones[index].add(phones[index].ledger.change(NOON.plusSeconds(if (index == latest) 2 else 1)))
            }
            for (index in listOf(first, 1 - first, first)) sync(phones[index], remote)

            assertEquals(phones[0].ledger, phones[1].ledger)
            for (phone in phones) check(phone.ledger, latest)
        }
    }

    private fun paid(merchant: String, categoryId: String) = expense("10.00", TODAY.minusDays(1), categoryId).copy(merchant = merchant)

    private fun ownTransfer() = newOwnTransfer(OwnTransferDraft("10", TODAY, "Kantor"), Direction.Out, "Anna", NOON)

    private fun Ledger.decided(before: Dated?, decision: Transaction, now: Instant = NOON, onlyThis: Boolean = false, alike: List<BankTransaction> = emptyList()) =
        this + decide(before, decision, now, onlyThis, alike = alike)

    /** The Review of a payment to someone new. */
    private fun Ledger.paidTo(name: String, categoryId: String, now: Instant = NOON.minusSeconds(60)): Ledger {
        val payment = bankTransaction("10.00", name)
        return (this + ledgerWith(listOf(payment))).decided(payment, paid(name, categoryId), now)
    }

    /** What BeSave makes of the next payment to [name], or money from it. */
    private fun Ledger.recognised(name: String, direction: Direction = Direction.Out) = recognise(bankTransaction("7.00", name, direction))
        ?.also { assertEquals(BESAVE, it.savedBy) }

    private fun Ledger.next(name: String): Pair<String, String?>? = (recognised(name) as Expense?)
        ?.let { (this + ledgerWith(listOf(it))).at(it.id) }

    private fun Ledger.at(id: String) = expenses.getValue(id).let { otherSideOf(it) to it.categoryId }

    private fun Ledger.showWhatTheyCountFor() {
        for (expense in expenses.values) assertTrue(isSameName(merchantOf(expense)!!.name, merchantNameOf(expense)))
    }

    private fun Ledger.called(name: String) = sortedMerchants().first { it.name == name }

    /** The Merchants that a User has decided about. */
    private fun Ledger.saved() = merchantVersions.map { it.id }.toSet().map(merchants::getValue)
}
