package io.github.filipbe.besave.orders

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.reviewing.Decision
import io.github.filipbe.besave.banks.reviewing.JointReview
import io.github.filipbe.besave.banks.reviewing.amountIn
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.dismiss
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.banks.reviewing.likelyDecisionAbout
import io.github.filipbe.besave.banks.reviewing.questionsAbout
import io.github.filipbe.besave.banks.reviewing.similarTo
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.files
import io.github.filipbe.besave.ledger.ledgerFrom
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.ledger.toJson
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.merchants.askAbout
import io.github.filipbe.besave.merchants.editMerchant
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.namesOf
import io.github.filipbe.besave.merchants.takeNameOut
import io.github.filipbe.besave.refund
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.manualentry.ExpenseDraft
import io.github.filipbe.besave.transactions.manualentry.newExpense
import io.github.filipbe.besave.transactions.manualentry.toDraft
import io.github.filipbe.besave.transactions.manualentry.withUsualCategories
import io.github.filipbe.besave.transactions.splitting.partDraftsOf
import io.github.filipbe.besave.transactions.splitting.withPart
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val FOOD = "zakupy-spozywcze"
private const val COSMETICS = "kosmetyki"

/** What an Order changes about its payment, once it is in the Ledger. */
class OrderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val start = ledgerOf()
    private val pantryKnown = start + start.addMerchant(listOf("Zdrowa Spiżarnia"), "Zdrowa Spiżarnia", FOOD, "Anna", NOON)

    // ---- One seller

    // @id:orders/finding-orders/known-seller
    @Test
    fun `makes an Expense at a known seller, like any payment there`() {
        val payment = bankTransaction("89.99", "Allegro")
        val phone = phoneWith(pantryKnown + ledgerWith(listOf(payment, order(payment, "Zdrowa Spiżarnia" to "89.99"))))

        val expense = phone.ledger.expenses.getValue(payment.id)
        assertEquals(listOf("Zdrowa Spiżarnia", FOOD, BESAVE, payment.savedAt.plusMillis(1)), expense.run { listOf(merchant, categoryId, savedBy, savedAt) })
        assertEquals(pantryKnown.merchantVersions.single().id, expense.merchantId)
        assertEquals("Rzecz", phone.ledger.orders.getValue(payment.id).sellers.single().items.single().name)
    }

    // @id:orders/finding-orders/new-seller
    @Test
    fun `reviews a new seller once, also with payments that name it at the bank`() {
        val payments = listOf(bankTransaction("20.00", "Allegro"), bankTransaction("30.00", "PayU"), bankTransaction("40.00", "ZDROWA SPIŻARNIA"))
        val phone = phoneWith(ledgerOf(*payments.toTypedArray(), order(payments[0], "Zdrowa Spiżarnia" to "20.00"), order(payments[1], "Zdrowa Spiżarnia" to "30.00")))
        val review = phone.ledger.findReviews().joint.single()
        assertEquals("Zdrowa Spiżarnia" to 3, review.name to review.bankTransactions.size)

        phone.review(review, FOOD)

        assertEquals(List(3) { "Zdrowa Spiżarnia" to FOOD }, payments.map { phone.ledger.expenses.getValue(it.id).run { merchant to categoryId } })
        val next = bankTransaction("5.00", "Allegro")
        phone.add(ledgerWith(listOf(next, order(next, "zdrowa spiżarnia" to "5.00"))))
        assertEquals(FOOD, phone.ledger.expenses[next.id]?.categoryId)
        assertEquals(listOf("Zdrowa Spiżarnia"), phone.ledger.namesOf(phone.ledger.merchantNamed("Zdrowa Spiżarnia")!!))
    }

    @Test
    fun `gives a seller to a Merchant that the User calls something else`() {
        val payment = bankTransaction("20.00", "Allegro")
        val phone = phoneWith(pantryKnown + ledgerWith(listOf(payment, order(payment, "SPIŻARNIA SP. Z O.O." to "20.00"))))
        val pantry = phone.ledger.merchantNamed("Zdrowa Spiżarnia")!!
        val review = phone.ledger.findReviews().joint.single()
        phone.add(phone.ledger.decideAll(review, expense("1.00", categoryId = FOOD).copy(merchant = pantry.name, merchantId = pantry.id)))

        assertEquals(pantry.id, phone.ledger.expenses.getValue(payment.id).merchantId)
        assertEquals(pantry.id, phone.ledger.merchantNamed("SPIŻARNIA SP. Z O.O.")?.id)
        // It can be taken out again, and does not follow the Payment Service then.
        val taken = phone.ledger + phone.ledger.takeNameOut("SPIŻARNIA SP. Z O.O.", "Anna", NOON.plusSeconds(9))
        val next = bankTransaction("5.00", "Allegro")
        assertNull((taken + ledgerWith(listOf(next, order(next, "SPIŻARNIA SP. Z O.O." to "5.00")))).recognise(next))
    }

    @Test
    fun `asks when an Expense at a seller gets another Category, and changes the next ones`() {
        val (payment, other) = List(2) { bankTransaction("20.00", "Allegro") }
        val phone = phoneWith(pantryKnown + ledgerWith(listOf(payment, order(payment, "Zdrowa Spiżarnia" to "20.00"))))
        val before = phone.ledger.expenses.getValue(payment.id)
        val edited = newExpense(phone.ledger.toDraft(before).copy(categoryId = "inne"), "Anna", NOON)

        assertEquals(listOf("Zdrowa Spiżarnia"), phone.ledger.questionsAbout(before, edited, NOON).map { it.name })
        phone.add(phone.ledger.decide(before, edited, NOON.plusSeconds(1)))
        phone.add(ledgerWith(listOf(other, order(other, "Zdrowa Spiżarnia" to "20.00"))))
        assertEquals("inne", phone.ledger.expenses[other.id]?.categoryId)
    }

    // @id:orders/finding-orders/names-only-the-item
    @Test
    fun `decides by itself what a marketplace got`() {
        val payment = bankTransaction("300.00", "PayU")
        val ledger = ledgerOf(payment, order(payment, "GRUPA OLX SP. Z O.O." to "300.00", item = "Rower dziecięcy"))
        assertEquals(listOf(payment), ledger.findReviews().single.values.flatten())
        assertTrue(ledger.findReviews().joint.isEmpty())
    }

    // ---- Several sellers

    // @id:orders/finding-orders/several-sellers
    @Test
    fun `divides a payment once its new seller has a Category`() {
        val payment = bankTransaction("100.00", "Allegro")
        val phone = phoneWith(pantryKnown + ledgerWith(listOf(payment, order(payment, "Mydlarnia" to "60.00", "Zdrowa Spiżarnia" to "40.00"))))
        val review = phone.ledger.findReviews().joint.single()
        assertEquals("Mydlarnia" to "60.00".toBigDecimal(), review.name to phone.ledger.amountIn(review, payment))

        phone.review(review, COSMETICS)

        val expense = phone.ledger.expenses.getValue(payment.id)
        assertEquals("100.00".toBigDecimal() to null, expense.amountPLN to expense.categoryId)
        assertEquals(
            listOf(listOf("60.00", "Mydlarnia", COSMETICS), listOf("40.00", "Zdrowa Spiżarnia", FOOD)),
            expense.parts.map { listOf("${it.amountPLN}", it.merchant, it.categoryId) },
        )
        assertEquals("Allegro" to true, expense.merchant to expense.onlyThis)
    }

    // @id:orders/finding-orders/two-new-sellers
    @Test
    fun `waits until both new sellers have a Category`() {
        val payment = bankTransaction("100.00", "Allegro")
        val phone = phoneWith(ledgerOf(payment, order(payment, "Mydlarnia" to "60.00", "Zdrowa Spiżarnia" to "40.00")))
        assertEquals(setOf("Mydlarnia", "Zdrowa Spiżarnia"), phone.ledger.findReviews().joint.map { it.name }.toSet())

        phone.review(phone.ledger.findReviews().joint.single { it.name == "Mydlarnia" }, COSMETICS)
        assertTrue(phone.ledger.expenses.isEmpty())
        assertEquals(listOf("Zdrowa Spiżarnia" to listOf(payment)), phone.ledger.findReviews().joint.map { it.name to it.bankTransactions })

        phone.review(phone.ledger.findReviews().joint.single(), FOOD)
        assertEquals(setOf(COSMETICS, FOOD), phone.ledger.expenses.getValue(payment.id).parts.map { it.categoryId }.toSet())
    }

    @Test
    fun `reviews sellers with similar names together, also if they share a payment`() {
        val (both, alone) = bankTransaction("100.00", "Allegro") to bankTransaction("5.00", "MYDLARNIA 2")
        val phone = phoneWith(ledgerOf(both, alone, order(both, "Mydlarnia" to "60.00", "Mydlarnia 3" to "40.00")))
        val reviews = phone.ledger.findReviews()
        val review = reviews.joint.single { it.name == "Mydlarnia" }
        val all = listOf(review) + reviews.similarTo(review)
        assertEquals(3, all.size)

        val bankTransactions = all.flatMap { it.bankTransactions }.distinct()
        phone.add(
            phone.ledger.run {
                val decision = expense("1.00", categoryId = COSMETICS).copy(merchant = "Mydlarnia")
                decide(bankTransactions.first(), decision, NOON, alike = bankTransactions.drop(1), names = all.flatMap { it.names })
            }
        )

        assertTrue(phone.ledger.toReview.isEmpty())
        assertEquals(COSMETICS, phone.ledger.expenses.getValue(alone.id).categoryId)
        assertEquals(1, phone.ledger.expenses.getValue(both.id).parts.map { it.merchantId }.toSet().size)
        assertEquals(1, phone.ledger.merchantVersions.size)
    }

    @Test
    fun `decides a payment to several sellers by itself, and learns who they are`() {
        val payment = bankTransaction("100.00", "Allegro")
        val phone = phoneWith(pantryKnown + ledgerWith(listOf(payment, order(payment, "MYDLARNIA SP. Z O.O." to "60.00", "Zdrowa Spiżarnia" to "40.00"))))
        val parts = phone.ledger.run { withUsualCategories(ExpenseDraft(date = payment.date, parts = partDraftsOf(payment))) }.parts
        assertEquals(listOf(listOf("60.00", "MYDLARNIA SP. Z O.O.", null), listOf("40.00", "Zdrowa Spiżarnia", FOOD)), parts.map { listOf(it.amount, it.merchant, it.categoryId) })

        val filledIn = parts.map { if (it.categoryId == null) it.copy(merchant = "Mydlarnia", categoryId = COSMETICS) else it }
        val decision = newExpense(ExpenseDraft("100.00", payment.date, merchant = "Allegro", parts = filledIn), "Anna", NOON)
        assertTrue(phone.ledger.questionsAbout(payment, decision, NOON, onlyThis = true).isEmpty())
        phone.add(phone.ledger.decide(payment, decision, NOON, onlyThis = true))

        val soap = phone.ledger.merchantNamed("MYDLARNIA SP. Z O.O.")!!
        assertEquals("Mydlarnia" to COSMETICS, soap.name to soap.categoryId)

        // Another Merchant for the same seller is a question, as for a whole Expense.
        val before = phone.ledger.expenses.getValue(payment.id)
        val pantry = phone.ledger.merchantNamed("Zdrowa Spiżarnia")!!
        val draft = phone.ledger.toDraft(before).run { copy(parts = this.parts.map { if (it.merchant == "Mydlarnia") it.copy(merchant = pantry.name, merchantId = pantry.id, categoryId = FOOD) else it }) }
        val moved = newExpense(draft, "Anna", NOON)
        val question = phone.ledger.questionsAbout(before, moved, NOON).single()
        assertEquals("MYDLARNIA SP. Z O.O." to "Zdrowa Spiżarnia", question.name to question.merchant)
        assertEquals(soap.id, (phone.ledger + phone.ledger.decide(before, moved, NOON)).merchantNamed("MYDLARNIA SP. Z O.O.")?.id)
        val fromNowOn = phone.ledger + phone.ledger.decide(before, moved, NOON, partsFromNowOn = mapOf(question.partId!! to emptySet()))
        assertEquals("Zdrowa Spiżarnia", fromNowOn.merchantNamed("MYDLARNIA SP. Z O.O.")?.name)
    }

    /** As long as its Part was at the Merchant of the whole Expense, nobody said anything about the seller. */
    @Test
    fun `asks about a seller whose Part gets the Merchant that the whole Expense had`() {
        val payment = bankTransaction("100.00", "Allegro")
        val known = pantryKnown + listOf("Mydlarnia" to COSMETICS, "Lidl" to FOOD).map { (name, categoryId) -> start.addMerchant(listOf(name), name, categoryId, "Anna", NOON) }.reduce(Ledger::plus)
        val phone = phoneWith(known + ledgerWith(listOf(payment, order(payment, "Mydlarnia" to "60.00", "Zdrowa Spiżarnia" to "40.00"))))
        val lidl = phone.ledger.merchantNamed("Lidl")!!
        fun ExpenseDraft.withPantryAt(merchant: String, id: String?) = withPart(parts.single { it.amount == "40.00" }.copy(merchant = merchant, merchantId = id))

        val imported = phone.ledger.expenses.getValue(payment.id)
        val draft = phone.ledger.toDraft(imported)
        val allAtLidl = draft.copy(merchant = "Lidl", merchantId = lidl.id).withPantryAt("", null)
        phone.add(phone.ledger.decide(imported, newExpense(allAtLidl, "Anna", NOON), NOON))

        val apart = newExpense(draft.withPantryAt("Lidl", lidl.id), "Anna", NOON)
        val question = phone.ledger.questionsAbout(phone.ledger.expenses.getValue(payment.id), apart, NOON).single()
        assertEquals("Zdrowa Spiżarnia" to "Lidl", question.name to question.merchant)
    }

    /** They have the bank's name, like the shared one, but nobody knows who got them. */
    @Test
    fun `decides about a seller and not about others with the same name at the bank`() {
        val payments = listOf("100.00", "7.00", "8.00").map { bankTransaction(it, "Allegro") }
        val start = ledgerOf(*payments.toTypedArray(), order(payments[0], "Mydlarnia" to "60.00", "Spiżarnia" to "40.00"))
        val allegro = start.merchantNamed("Allegro")!!
        val changes = listOf(
            start.editMerchant(allegro, "Allegro", categoryId = null, alwaysAsk = false, "Anna", NOON),
            start.takeNameOut("Allegro", "Anna", NOON),
        )
        for (ledger in changes.map { start + it }) {
            val review = ledger.findReviews().joint.single { it.name == "Mydlarnia" }
            val decided = ledger + ledger.decideAll(review, expense("60.00", categoryId = "kosmetyki").copy(merchant = "Mydlarnia"))

            assertEquals("kosmetyki", decided.merchantNamed("Mydlarnia")?.categoryId)
            assertTrue(decided.expenses.isEmpty())
            assertEquals(payments.map { it.id }.toSet(), decided.toReview.keys)
        }
    }

    @Test
    fun `makes one Expense of several sellers if the User wants that`() {
        val payment = bankTransaction("100.00", "Allegro")
        val phone = phoneWith(ledgerOf(payment, order(payment, "Mydlarnia" to "60.00", "Zdrowa Spiżarnia" to "40.00")))
        phone.add(phone.ledger.decide(payment, expense("100.00", categoryId = "prezenty").copy(merchant = "Allegro"), NOON, onlyThis = true))
        assertEquals("prezenty", phone.ledger.expenses.getValue(payment.id).categoryId)
        assertTrue(phone.ledger.merchantVersions.isEmpty())
    }

    @Test
    fun `decides a payment by itself if one of its sellers always asks`() {
        val payment = bankTransaction("100.00", "Allegro")
        val phone = phoneWith(ledgerOf(payment, order(payment, "Mydlarnia" to "60.00", "Wszystko i nic" to "40.00")))
        phone.add(phone.ledger.askAbout(listOf("Wszystko i nic"), known = null, "Anna", NOON))
        assertEquals(listOf(payment), phone.ledger.findReviews().single.values.flatten())
        assertTrue(phone.ledger.findReviews().joint.isEmpty())
    }

    @Test
    fun `never divides into Parts that do not add up`() {
        val payment = bankTransaction("100.00", "Allegro")
        val phone = phoneWith(pantryKnown + ledgerWith(listOf(payment, order(payment, "Zdrowa Spiżarnia" to "60.00", "ZDROWA SPIŻARNIA 2" to "39.99"))))
        assertEquals(listOf(payment), phone.ledger.findReviews().single.values.flatten())
    }

    // ---- What a User decided

    @Test
    fun `leaves alone what a User has decided, whenever the Order arrives`() {
        val (decided, dismissed, nameless) = listOf(bankTransaction("20.00", "Allegro"), bankTransaction("20.00", "Allegro"), bankTransaction("20.00"))
        val phone = phoneWith(pantryKnown + ledgerWith(listOf(decided, dismissed, nameless)))
        phone.add(phone.ledger.decide(decided, expense("20.00", categoryId = "prezenty").copy(merchant = "Ktoś"), NOON))
        phone.add(phone.ledger.decide(nameless, expense("20.00", categoryId = "prezenty"), NOON))
        phone.add(phone.ledger.dismiss(dismissed, "Anna", NOON))
        phone.add(ledgerWith(listOf(decided, dismissed, nameless).map { order(it, "Nowa" to "20.00", at = NOON.plusSeconds(5)) }))

        assertEquals("prezenty" to "Ktoś", phone.ledger.expenses.getValue(decided.id).run { categoryId to merchant })
        assertEquals(setOf(decided.id, nameless.id), phone.ledger.expenses.keys)
        assertTrue(phone.ledger.toReview.isEmpty())
        // The decisions were not about the seller, whom nobody knew yet.
        assertNull(phone.ledger.merchantNamed("Nowa"))
    }

    @Test
    fun `keeps the sellers if another phone saves later that it only went to Allegro`() {
        val payment = bankTransaction("20.00", "PayU")
        val seller = order(payment, "Nowa" to "20.00")
        val onlyAllegro = Order(payment.id, "later", null, payment.addedAt, listOf(Seller("Allegro sp. z o.o.", "20.00".toBigDecimal(), emptyList())), null, emptySet(), BESAVE, NOON.plusSeconds(9))
        assertEquals(seller, ledgerOf(payment, onlyAllegro, seller).orders[payment.id])
        assertEquals("Nowa", ledgerOf(payment, onlyAllegro, seller).nameOf(payment))
    }

    @Test
    fun `follows the later of two Orders that were found offline, on both phones`() = runTest {
        val payment = bankTransaction("20.00", "PayU")
        val remote = LocalFolder(folder.newFolder())
        val phones = List(2) { phoneWith(ledgerOf(payment)) }
        phones[0].add(ledgerWith(listOf(order(payment, "Pierwsza" to "20.00"))))
        phones[1].add(ledgerWith(listOf(order(payment, "Druga" to "20.00", at = NOON.plusSeconds(1)))))
        for (phone in phones + phones) sync(phone, remote)
        assertEquals(phones[0].ledger, phones[1].ledger)
        assertEquals("Druga", phones[0].ledger.findReviews().joint.single().name)
    }

    @Test
    fun `follows the Order that a User picked, not a later one that another phone found by itself`() = runTest {
        val known = start + start.addMerchant(listOf("Druga"), "Druga", FOOD, "Anna", NOON)
        for (isPickedKnown in listOf(false, true)) for (pickedFirst in listOf(false, true)) {
            val payment = bankTransaction("20.00", "Allegro")
            val merchants = if (isPickedKnown) known + known.addMerchant(listOf("Mydlarnia"), "Mydlarnia", COSMETICS, "Anna", NOON) else known
            val remote = LocalFolder(folder.newFolder())
            val phones = List(2) { phoneWith(merchants + ledgerWith(listOf(payment))) }
            phones[0].add(ledgerWith(listOf(order(payment, "Mydlarnia" to "20.00").copy(savedBy = "Anna"))))
            phones[1].add(ledgerWith(listOf(order(payment, "Druga" to "20.00", at = NOON.plusSeconds(1)))))
            val order = if (pickedFirst) phones else phones.reversed()
            for (phone in order + order + order) sync(phone, remote)

            assertEquals(phones[0].ledger, phones[1].ledger)
            val ledger = phones[0].ledger
            assertEquals("Mydlarnia", ledger.nameOf(payment))
            assertEquals(if (isPickedKnown) "Mydlarnia" else null, ledger.expenses[payment.id]?.merchant)
            assertEquals(if (isPickedKnown) emptyList() else listOf("Mydlarnia"), ledger.findReviews().joint.map { it.name })
        }
    }

    @Test
    fun `shows the Expense of the Order that counts, also between two that BeSave found`() = runTest {
        val payment = bankTransaction("20.00", "Allegro")
        val sellers = listOf("Pierwsza", "Druga")
        val merchants = sellers.fold(start) { all, name -> all + all.addMerchant(listOf(name), name, FOOD, "Anna", NOON) }
        val orders = sellers.mapIndexed { index, name -> order(payment, name to "20.00", at = NOON.plusSeconds(index.toLong())) }
        for (order in listOf(orders, orders.reversed())) {
            val phone = phoneWith(merchants + ledgerWith(listOf(payment)))
            for (one in order) phone.add(ledgerWith(listOf(one)))
            assertEquals("Druga", phone.ledger.expenses.getValue(payment.id).merchant)
        }
        // What a User made of it stays, whatever Order they saw.
        val phone = phoneWith(merchants + ledgerWith(listOf(payment, orders[0])))
        val before = phone.ledger.expenses.getValue(payment.id)
        phone.add(phone.ledger.decide(before, newExpense(phone.ledger.toDraft(before).copy(note = "mine"), "Anna", NOON), NOON))
        phone.add(ledgerWith(listOf(orders[1])))
        assertEquals("Pierwsza" to "mine", phone.ledger.expenses.getValue(payment.id).run { merchant to note })
    }

    @Test
    fun `keeps a refunded Expense whose Order no longer counts, in whichever order everything arrives`() {
        val payment = bankTransaction("50.00", "Allegro")
        val orders = listOf("Pierwsza", "Druga").mapIndexed { index, name -> order(payment, name to "50.00", at = NOON.plusSeconds(index.toLong())) }
        for (isOtherKnown in listOf(false, true)) {
            val known = if (isOtherKnown) listOf("Pierwsza", "Druga") else listOf("Pierwsza")
            val base = known.fold(start) { all, name -> all + all.addMerchant(listOf(name), name, FOOD, "Anna", NOON) } + ledgerWith(listOf(payment))
            val made = phoneWith(base + ledgerWith(listOf(orders[0]))).ledger.expenses.getValue(payment.id)
            val byHand = refund("10.00", made)
            // The bank's money back, which a User made a Refund.
            val moneyBack = bankTransaction("10.00", "Allegro", Direction.In)
            val imported = byHand.copy(id = moneyBack.id, replaces = moneyBack.version)

            for (back in listOf(listOf(byHand), listOf(moneyBack, imported))) {
                val news = listOf(listOf(orders[1]), listOf(made), back)
                val orderings = listOf(listOf(0, 1, 2), listOf(0, 2, 1), listOf(1, 0, 2), listOf(1, 2, 0), listOf(2, 0, 1), listOf(2, 1, 0))
                val phones = orderings.map { ordering -> phoneWith(base).also { phone -> for (index in ordering) phone.add(ledgerWith(news[index])) } } +
                    phoneWith(base + ledgerWith(news.flatten()))
                val all = phones.fold(Ledger()) { all, phone -> all + phone.ledger }
                for (phone in phones) {
                    phone.add(all) // As after a sync.
                    assertEquals(all, phone.ledger)
                    assertEquals(if (isOtherKnown) "Druga" else "Pierwsza", phone.ledger.expenses.getValue(payment.id).merchant)
                    assertEquals(listOf("10.00"), phone.ledger.refunds.values.map { "${it.amountPLN}" })
                    assertTrue(phone.ledger.toReview.isEmpty())
                }
                // Without the Refund, it waits for the seller of the Order that counts.
                val refund = back.filterIsInstance<Refund>().single()
                val deleted = phones[0].ledger + ledgerWith(listOf(refund.copy(version = "deleted", deleted = true, savedAt = NOON.plusSeconds(9))))
                assertEquals(isOtherKnown, payment.id in deleted.expenses)
            }
        }
    }

    @Test
    fun `is in the file of its Bank Transaction, and survives it`() {
        val payment = bankTransaction("100.00", "Allegro")
        val refund = bankTransaction("5.00", "PayU", Direction.In)
        val back = Order(refund.id, "v", null, refund.addedAt, emptyList(), OriginalPayment("50.00".toBigDecimal(), TODAY), setOf("a"), BESAVE, NOON)
        val ledger = ledgerOf(payment, refund, back, order(payment, "Mydlarnia" to "60.00", "Zdrowa Spiżarnia" to "40.00"))
        val files = ledger.files().mapValues { (_, content) -> ledgerFrom(content.toJson()) }
        assertEquals(2, files.getValue("transactions-2026-12.json").orderVersions.size)
        assertEquals(ledger, files.values.fold(Ledger()) { all, file -> all + file })
        assertEquals(phoneWith(ledger).also { it.open() }.ledger.orders, ledger.orders)
    }

    // ---- Money back

    // @id:orders/finding-orders/refund-notice
    @Test
    fun `finds the Expense that the money came back from`() {
        val (third, fifth) = listOf("2026-05-03", "2026-05-05").map { expense("200.00", LocalDate.parse(it)).copy(merchant = "Zalando") }
        val money = bankTransaction("80.00", "PayU", Direction.In, day = LocalDate.parse("2026-05-20"))
        fun refunded(day: String, vararg expenses: Expense): Pair<Expense?, Decision> {
            val back = Order(money.id, "v", null, money.addedAt, emptyList(), OriginalPayment("200.00".toBigDecimal(), LocalDate.parse(day)), setOf("a"), BESAVE, NOON)
            return ledgerOf(money, back, *expenses).run { refundedExpense(money) to likelyDecisionAbout(money) }
        }

        assertEquals(fifth to Decision.Refund, refunded("2026-05-05", third, fifth))
        // The bank dated it a day later.
        assertEquals(fifth to Decision.Refund, refunded("2026-05-04", fifth))
        // Nobody knows which one, or there is none.
        assertEquals(null to Decision.Income, refunded("2026-05-05", fifth, fifth.copy(id = "other")))
        assertEquals(null to Decision.Income, refunded("2026-05-02", third, fifth))
        assertEquals(null to Decision.Income, refunded("2026-05-05", third.copy(date = LocalDate.parse("2026-04-01"))))
        assertEquals(null to Decision.Income, refunded("2026-05-05", fifth.copy(amountPLN = "199.99".toBigDecimal())))
        assertEquals(Decision.Income, ledgerOf(money, fifth).likelyDecisionAbout(money))
    }

    // ---- What the tests need

    private fun order(payment: BankTransaction, vararg sellers: Pair<String, String>, item: String = "Rzecz", at: Instant = NOON) = Order(
        id = payment.id,
        version = "$sellers$at",
        replaces = null,
        addedAt = payment.addedAt,
        sellers = sellers.map { (name, amount) -> Seller(name, amount.toBigDecimal(), listOf(Item(item, 1, amount.toBigDecimal()))) },
        refundOf = null,
        sources = setOf("email ${payment.id}"),
        savedBy = BESAVE,
        savedAt = at,
    )

    private fun phoneWith(ledger: Ledger) = PhoneLedger(folder.newFolder()).also { it.add(ledger) }

    private fun PhoneLedger.review(review: JointReview, categoryId: String) =
        add(ledger.decideAll(review, expense("1.00", categoryId = categoryId).copy(merchant = review.name)))

    /** As the screen does. */
    private fun Ledger.decideAll(review: JointReview, decision: Expense): Ledger {
        assertTrue(questionsAbout(review.bankTransactions.first(), decision, NOON, name = review.names.first()).isEmpty())
        return decide(review.bankTransactions.first(), decision, NOON, alike = review.bankTransactions.drop(1), names = review.names)
    }
}
