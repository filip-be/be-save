package io.github.filipbe.besave.transactions.splitting

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.YESTERDAY_NOON
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.questionsAbout
import io.github.filipbe.besave.banks.reviewing.refundableExpenses
import io.github.filipbe.besave.categories.retireCategory
import io.github.filipbe.besave.dividedInto
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerFrom
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.ledger.toJson
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.merchants.editMerchant
import io.github.filipbe.besave.merchants.findMerchants
import io.github.filipbe.besave.merchants.joinMerchants
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.overview.Period
import io.github.filipbe.besave.overview.RefundsCount
import io.github.filipbe.besave.overview.overview
import io.github.filipbe.besave.part
import io.github.filipbe.besave.refund
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Part
import io.github.filipbe.besave.transactions.PartProblem
import io.github.filipbe.besave.transactions.PartsProblem
import io.github.filipbe.besave.transactions.categoriesOf
import io.github.filipbe.besave.transactions.manualentry.ExpenseDraft
import io.github.filipbe.besave.transactions.manualentry.newExpense
import io.github.filipbe.besave.transactions.manualentry.problemsWith
import io.github.filipbe.besave.transactions.manualentry.toDraft
import io.github.filipbe.besave.transactions.refunds.RefundDraft
import io.github.filipbe.besave.transactions.refunds.addRefund
import io.github.filipbe.besave.transactions.refunds.editRefund
import io.github.filipbe.besave.transactions.refunds.problemsWith
import io.github.filipbe.besave.transactions.refunds.toDraft
import io.github.filipbe.besave.transactions.transactions
import java.time.YearMonth
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SplittingTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val soap = part("60.00", "kosmetyki")
    private val milk = part("40.00", "zakupy-spozywcze")
    private val order = expense("100.00", TODAY.minusDays(3)).copy(merchant = "Allegro").dividedInto(soap, milk)

    // ---- Counting

    // @id:transactions/splitting/counts-in-each-category
    @Test
    fun `counts each Part in its own Category, and the Expense once`() {
        val whole = expense("100.00", TODAY.minusDays(3), "inne").copy(merchant = "Allegro")
        val draft = ledgerOf(whole).toDraft(whole).copy(parts = listOf(draft("60", "kosmetyki"), draft("40", "zakupy-spozywcze")))
        assertTrue(ledgerOf(whole).problemsWith(draft, whole, TODAY).isEmpty())

        val divided = ledgerOf(whole).edited(whole, draft)

        assertEquals("100.00", divided.transactions.single().amountPLN.toString())
        assertEquals(listOf("Kosmetyki", "Zakupy spożywcze"), divided.categoriesOf(divided.transactions.single()).map { it.name })
        assertEquals(mapOf("kosmetyki" to "60.00", "zakupy-spozywcze" to "40.00"), divided.counted())
        assertEquals("100.00", divided.december().total.toString())
        assertEquals(listOf("100.00"), divided.december().months.map { it.total.toString() })
    }

    // @id:transactions/splitting/adds-up
    @Test
    fun `refuses Parts that do not add up to the grosz`() {
        fun draftOf(vararg amounts: String) = ExpenseDraft("100", TODAY, merchant = "Allegro", parts = amounts.map { draft(it, "inne") })
        fun problemsAt(vararg amounts: String) = ledgerOf().problemsWith(draftOf(*amounts), null, TODAY)

        assertEquals("40.00", draftOf("60.00", "").left.toString())
        for ((amounts, left) in listOf(arrayOf("60", "39.99") to "0.01", arrayOf("60", "40.01") to "-0.01", arrayOf("60", "30", "20") to "-10")) {
            assertEquals(listOf(PartsProblem.NotAddingUp(left.toBigDecimal())), problemsAt(*amounts))
        }
        assertTrue(problemsAt("60", "40").isEmpty())
        assertTrue(problemsAt("33.33", "33.33", "33.34").isEmpty())
        assertEquals(listOf(PartsProblem.OnlyOne), problemsAt("100"))
    }

    @Test
    fun `refuses to change only the amount of a divided Expense`() {
        val draft = ledgerOf(order).toDraft(order)

        assertTrue(ledgerOf(order).problemsWith(draft.copy(note = "gift"), order, TODAY).isEmpty())
        for ((amount, left) in listOf("100.01" to "0.01", "99.99" to "-0.01")) {
            assertEquals(listOf(PartsProblem.NotAddingUp(left.toBigDecimal())), ledgerOf(order).problemsWith(draft.copy(amount = amount), order, TODAY))
        }
    }

    @Test
    fun `refuses a Part without an amount above zero or without a Category`() {
        val nothing = draft("0", "inne")
        val uncategorised = draft("100", null)
        val problems = ledgerOf().problemsWith(ExpenseDraft("100", TODAY, merchant = "Allegro", parts = listOf(nothing, uncategorised)), null, TODAY)

        assertEquals(listOf(PartProblem(nothing.id, AmountProblem.NotAboveZero), PartProblem(uncategorised.id, CategoryMissing)), problems)
    }

    // @id:transactions/splitting/joins-again
    @Test
    fun `counts an Expense in one Category again after joining its Parts`() {
        val draft = ledgerOf(order).toDraft(order).copy(parts = emptyList())
        assertEquals(listOf(CategoryMissing), ledgerOf(order).problemsWith(draft, order, TODAY))

        val joined = ledgerOf(order).edited(order, draft.copy(categoryId = "inne"))

        assertEquals(mapOf("inne" to "100.00"), joined.counted())
    }

    @Test
    fun `counts and keeps a Retired Category that only a Part has, and leaves out what has not arrived yet`() {
        val ledger = ledgerOf(order).let { it + it.retireCategory(it.categories.getValue("kosmetyki"), "Anna", NOON) }
        assertEquals("60.00", ledger.counted()["kosmetyki"])
        assertTrue(ledger.problemsWith(ledger.toDraft(order), order, TODAY).isEmpty())

        assertTrue(ledgerOf(order.dividedInto(soap, part("40.00", "not here yet"))).transactions.isEmpty())
    }

    @Test
    fun `keeps Parts in the files, and reads those from before there were any`() {
        val ledger = Ledger(expenseVersions = setOf(order), refundVersions = setOf(refund("40.00", of = order, part = milk)))
        assertEquals(ledger, ledgerFrom(ledger.toJson()))

        val older = Ledger(expenseVersions = setOf(expense("5.00")), refundVersions = setOf(refund("5.00", of = order)))
        val json = older.toJson()
        assertTrue("parts" !in json && "partId" !in json)
        assertEquals(older, ledgerFrom(json))
    }

    // ---- Refunds

    // @id:transactions/splitting/refund-of-a-part
    @Test
    fun `subtracts a Refund from its Part, and suggests the one with the same amount`() {
        val ledger = ledgerOf(order)
        assertEquals(milk, ledger.suggestedPart(order, "40".toBigDecimal()))
        for (amount in listOf("39.99", "100.00")) assertNull(ledger.suggestedPart(order, amount.toBigDecimal()))
        assertNull(ledger.suggestedPart(order, null))

        val refunded = ledger + addRefund(RefundDraft("40", TODAY, milk.id), order, "Anna", NOON)

        assertEquals(mapOf("kosmetyki" to "60.00", "zakupy-spozywcze" to "0.00"), refunded.counted())
        assertEquals("60.00", refunded.december().total.toString())
        assertEquals(listOf("Zakupy spożywcze"), refunded.categoriesOf(refunded.refunds.values.single()).map { it.name })
        assertNull("It already came back", refunded.suggestedPart(order, "40".toBigDecimal()))
    }

    // @id:transactions/splitting/refund-of-the-whole
    @Test
    fun `spreads a Refund of the whole over the Parts`() {
        for ((amount, cosmetics, food) in listOf(Triple("100.00", "0.00", "0.00"), Triple("50.00", "30.00", "20.00"))) {
            val refunded = ledgerOf(order) + addRefund(RefundDraft(amount, TODAY), order, "Anna", NOON)
            for (refundsCount in RefundsCount.entries) {
                assertEquals(mapOf("kosmetyki" to cosmetics, "zakupy-spozywcze" to food), refunded.counted(refundsCount))
            }
        }
    }

    @Test
    fun `spreads each Refund of the whole over what is left of the Parts, to the grosz`() {
        val third = expense("100.00").dividedInto(part("33.33", "kosmetyki"), part("33.33", "zakupy-spozywcze"), part("33.34", "inne"))
        val cents = List(3) { refund("0.01", of = third, savedAt = YESTERDAY_NOON.plusSeconds(it.toLong())) }
        val ofPart = refund("33.30", of = third, part = third.parts[0], savedAt = NOON)
        val rest = refund("66.67", of = third, savedAt = NOON)

        for (refunds in listOf(cents, cents + ofPart, cents + ofPart + rest)) {
            val ledger = ledgerOf(third, *refunds.toTypedArray())
            for (refund in refunds) assertEquals(refund.amountPLN, ledger.sharesOf(refund).sumOf { it.amountPLN })
            assertEquals(ledger.december().total, ledger.december().groups.sumOf { it.total })
            assertTrue(ledger.december().groups.flatMap { it.categories }.none { it.total.signum() < 0 })
        }
        assertEquals(setOf("0.00"), ledgerOf(third, *cents.toTypedArray(), ofPart, rest).counted().values.toSet())
    }

    @Test
    fun `still subtracts everything when Users who were offline refunded too much`() {
        val refunds = arrayOf(
            refund("60.00", of = order, part = soap),
            refund("60.00", of = order, part = soap),
            refund("40.00", of = order, part = milk),
            refund("10.00", of = order),
        )

        val ledger = ledgerOf(order, *refunds)

        assertEquals(mapOf("kosmetyki" to "-66.00", "zakupy-spozywcze" to "-4.00"), ledger.counted())
        assertEquals("-70.00", ledger.december().total.toString())
    }

    @Test
    fun `divides an amount in proportion without losing a grosz`() {
        fun divided(amount: String, vararg weights: String) = divide(amount.toBigDecimal(), weights.map { it.toBigDecimal() }).map { it.toString() }

        assertEquals(listOf("3.33", "3.34", "3.33"), divided("10.00", "1.00", "1.00", "1.00"))
        assertEquals(listOf("0.00", "10.00", "0.00"), divided("10.00", "0.00", "5.00", "0.00"))
    }

    @Test
    fun `refuses more than what is left of the Part or of the whole Expense`() {
        val ledger = ledgerOf(order, refund("30.00", of = order, part = milk), refund("50.00", of = order))
        fun leftFor(part: Part?) = (ledger.problemsWith(RefundDraft("100", TODAY, part?.id), order, null, TODAY).single() as AmountProblem.MoreThanLeft).left.toString()

        assertEquals("10.00", leftFor(milk))
        assertEquals("20.00", leftFor(soap))
        assertEquals("20.00", leftFor(null))
    }

    @Test
    fun `moves a Refund of the whole to a Part that has enough left`() {
        val refund = refund("50.00", of = order)
        val ledger = ledgerOf(order, refund)
        val draft = ledger.toDraft(refund)

        assertEquals(listOf(AmountProblem.MoreThanLeft("40.00".toBigDecimal())), ledger.problemsWith(draft.copy(partId = milk.id), order, refund, TODAY))
        assertTrue(ledger.problemsWith(draft.copy(partId = soap.id), order, refund, TODAY).isEmpty())

        val moved = ledger + ledger.editRefund(refund, draft.copy(partId = soap.id), "Anna", NOON)
        assertEquals(mapOf("kosmetyki" to "10.00", "zakupy-spozywcze" to "40.00"), moved.counted())
    }

    // @id:transactions/splitting/keeps-refunded-parts
    @Test
    fun `keeps a Part at least as large as its Refunds`() {
        val ledger = ledgerOf(order, refund("30.00", of = order, part = milk))
        val draft = ledger.toDraft(order)
        fun problemsWith(vararg parts: PartDraft) = ledger.problemsWith(draft.copy(parts = parts.asList()), order, TODAY)
        val (soapDraft, milkDraft) = draft.parts

        assertTrue(problemsWith(soapDraft.copy(amount = "70"), milkDraft.copy(amount = "30")).isEmpty())
        assertEquals(
            listOf(PartProblem(milk.id, AmountProblem.AlreadyRefunded("30.00".toBigDecimal()))),
            problemsWith(soapDraft.copy(amount = "70.01"), milkDraft.copy(amount = "29.99")),
        )
        val removed = PartsProblem.RefundedOneRemoved("40.00".toBigDecimal())
        assertEquals(listOf(removed), problemsWith(soapDraft, draft("40", "inne")))
        assertEquals(listOf(removed), ledger.problemsWith(draft.copy(categoryId = "inne", parts = emptyList()), order, TODAY))
    }

    // @id:transactions/splitting/part-is-gone
    @Test
    fun `subtracts a Refund from the whole Expense if another User removed its Part`() {
        val drafts = mapOf(
            ledgerOf(order).toDraft(order).copy(categoryId = "inne", parts = emptyList()) to mapOf("inne" to "80.00"),
            ledgerOf(order).toDraft(order).copy(parts = listOf(draft("50", "inne"), draft("50", "leki"))) to mapOf("inne" to "40.00", "leki" to "40.00"),
        )
        for ((draft, expected) in drafts) for (refundFirst in listOf(true, false)) runTest {
            val remote = LocalFolder(folder.newFolder())
            val phones = List(2) { PhoneLedger(folder.newFolder()) }
            phones[0].add(ledgerOf(order))
            for (phone in phones) sync(phone, remote)

            phones[0].add(addRefund(RefundDraft("20", TODAY, milk.id), order, "Anna", NOON))
            phones[1].add(phones[1].ledger.edit(order, draft))
            for (phone in if (refundFirst) phones + phones else phones.reversed() + phones.reversed()) sync(phone, remote)

            for (phone in phones) {
                assertEquals(expected, phone.ledger.counted())
                assertNull(phone.ledger.toDraft(phone.ledger.refunds.values.single()).partId)
            }
        }
    }

    // ---- Merchants and Reviews

    // @id:transactions/splitting/only-this-payment
    @Test
    fun `leaves the other payments to a new Merchant to their Review`() {
        val payments = List(3) { bankTransaction("100.00", "Lidl") }
        val ledger = ledgerOf(*payments.toTypedArray())
        val draft = ExpenseDraft("100", TODAY, merchant = "Lidl", parts = listOf(draft("60", "zakupy-spozywcze"), draft("40", "ubrania-i-obuwie", "LIDL")))
        val decision = newExpense(draft, "Anna", NOON)

        for (onlyThis in listOf(true, false)) {
            assertTrue(ledger.questionsAbout(payments[0], decision, NOON, onlyThis).isEmpty())
            val divided = ledger + ledger.decide(payments[0], decision, NOON, onlyThis)
            assertEquals(payments.drop(1).map { it.id }.toSet(), divided.toReview.keys)
            assertNull(divided.next("Lidl"))
            assertEquals(payments[0].id, divided.expenses.keys.single())
        }
    }

    @Test
    fun `does not change what BeSave knows about the Merchant of a divided Expense`() {
        val whole = expense("100.00", categoryId = "zakupy-spozywcze").copy(merchant = "Lidl")
        val before = ledgerOf(whole)

        val divided = before.edited(whole, before.toDraft(whole).copy(parts = listOf(draft("60", "ubrania-i-obuwie"), draft("40", "inne"))))
        assertEquals("zakupy-spozywcze", divided.next("Lidl"))

        val again = divided.expenses.getValue(whole.id)
        val changed = divided.edited(again, divided.toDraft(again).let { it.copy(parts = it.parts.map { part -> part.copy(categoryId = "leki") }) })
        assertEquals("zakupy-spozywcze", changed.next("Lidl"))
        assertEquals(mapOf("leki" to "100.00"), changed.counted())
    }

    @Test
    fun `makes a new Merchant of a Part known, also if two Parts have it`() {
        val payment = bankTransaction("100.00", "Allegro")
        val waiting = bankTransaction("9.00", "Mydlarnia")
        val ledger = ledgerOf(payment, waiting)
        val draft = ExpenseDraft("100", TODAY, merchant = "Allegro", parts = listOf(draft("60", "kosmetyki", "Mydlarnia"), draft("40", "prezenty", "mydlarnia ")))
        val decision = newExpense(draft, "Anna", NOON)
        assertTrue(ledger.questionsAbout(payment, decision, NOON).isEmpty())

        val divided = ledger + ledger.decide(payment, decision, NOON)

        val merchant = divided.merchantNamed("MYDLARNIA")!!
        assertEquals("kosmetyki", merchant.categoryId)
        assertEquals(listOf(merchant.id, merchant.id), divided.expenses.getValue(payment.id).parts.map { it.merchantId })
        assertEquals("kosmetyki", (divided.recognise(waiting) as Expense).categoryId)
        assertNull("Allegro still always asks", divided.next("Allegro"))
        assertEquals(listOf("Mydlarnia"), divided.findMerchants("mydl").map { it.name })
    }

    // @id:transactions/splitting/corrects-a-part
    @Test
    fun `asks whether another Category of a Part goes for its Merchant from now on`() {
        val (ledger, expense) = withMydlarnia()
        val decision = newExpense(ledger.withPresent(expense), "Anna", NOON)

        val question = ledger.questionsAbout(expense, decision, NOON).single()
        assertEquals(listOf("Mydlarnia", "Prezenty", null, expense.parts[0].id), listOf(question.name, question.category?.name, question.merchant, question.partId))

        val once = ledger + ledger.decide(expense, decision, NOON)
        assertEquals("kosmetyki", once.next("Mydlarnia"))
        val always = ledger + ledger.decide(expense, decision, NOON, partsFromNowOn = mapOf(expense.parts[0].id to emptySet()))
        assertEquals("prezenty", always.next("Mydlarnia"))
        for (after in listOf(once, always)) assertEquals("prezenty", after.expenses.getValue(expense.id).parts[0].categoryId)

        // What was only this one is not asked about again.
        val edited = once.expenses.getValue(expense.id)
        val correction = newExpense(once.toDraft(edited).copy(note = "gift"), "Anna", NOON)
        assertTrue(once.questionsAbout(edited, correction, NOON).isEmpty())
        assertEquals("kosmetyki", (once + once.decide(edited, correction, NOON)).next("Mydlarnia"))
    }

    // @id:transactions/splitting/corrects-a-part
    @Test
    fun `changes earlier Expenses and Parts at the same Merchant if the User ticks their Category`() {
        val (before, expense) = withMydlarnia()
        val whole = expense("5.00", categoryId = "kosmetyki").copy(merchant = "Mydlarnia")
        val other = expense("30.00").copy(merchant = "Allegro")
            .dividedInto(part("10.00", "kosmetyki", "Mydlarnia"), part("10.00", "kosmetyki", "Rossmann"), part("10.00", "inne", "Mydlarnia"))
        val ledger = before + ledgerWith(listOf(whole, other))
        val decision = newExpense(ledger.withPresent(expense), "Anna", NOON)

        val question = ledger.questionsAbout(expense, decision, NOON).single()
        assertEquals(setOf("Kosmetyki" to 2, "Inne" to 1), question.others.map { (category, others) -> category.name to others.size }.toSet())

        val changed = ledger + ledger.decide(expense, decision, NOON, partsFromNowOn = mapOf(question.partId!! to setOf("kosmetyki")))
        assertEquals("prezenty", changed.expenses.getValue(whole.id).categoryId)
        assertEquals(listOf("prezenty", "kosmetyki", "inne"), changed.expenses.getValue(other.id).parts.map { it.categoryId })

        // The other way round, a whole Expense also changes Parts.
        val later = NOON.plusSeconds(1)
        val again = changed.expenses.getValue(whole.id)
        val wholeDecision = newExpense(changed.toDraft(again).copy(categoryId = "leki"), "Anna", later)
        val asked = changed.questionsAbout(again, wholeDecision, later).single()
        assertEquals(setOf("Prezenty" to 2, "Inne" to 1), asked.others.map { (category, others) -> category.name to others.size }.toSet())
        val moved = changed + changed.decide(again, wholeDecision, later, othersFrom = setOf("inne"))
        assertEquals(listOf("prezenty", "kosmetyki", "leki"), moved.expenses.getValue(other.id).parts.map { it.categoryId })
    }

    @Test
    fun `follows a Merchant that only a Part has when it is renamed or joined`() {
        val (ledger, expense) = withMydlarnia()
        fun Ledger.shown() = toDraft(expenses.getValue(expense.id)).parts[0].merchant

        val mydlarnia = ledger.merchantNamed("Mydlarnia")!!
        val renamed = ledger + ledger.editMerchant(mydlarnia, "Mydło i spółka", "leki", false, "Anna", NOON)
        assertEquals("Mydło i spółka", renamed.shown())
        assertTrue(renamed.questionsAbout(expense, newExpense(renamed.toDraft(expense), "Anna", NOON), NOON).isEmpty())

        val rossmann = expense("5.00", categoryId = "leki").copy(merchant = "Rossmann")
        val joined = (ledger + ledgerWith(listOf(rossmann))).let { it + it.joinMerchants(mydlarnia, it.merchantNamed("Rossmann")!!, "Anna", NOON) }
        assertEquals("Rossmann", joined.shown())
        assertEquals("kosmetyki", joined.expenses.getValue(expense.id).parts[0].categoryId)
    }

    @Test
    fun `tells two Merchants apart that are called the same`() {
        val (before, expense) = withMydlarnia()
        val ledger = before + before.addMerchant(listOf("MYDLARNIA 2"), "Mydlarnia", "kosmetyki", "Anna", NOON)
        val other = ledger.merchantNamed("MYDLARNIA 2")!!
        val draft = ledger.toDraft(expense)
        val moved = draft.withPart(draft.parts[0].copy(merchantId = other.id))
        assertEquals(other.id, ledger.edited(expense, moved).expenses.getValue(expense.id).parts[0].merchantId)

        // The whole Expense can be at one of them, and its Part at the other one.
        val whole = moved.copy(merchant = "Mydlarnia", merchantId = ledger.merchantNamed("Mydlarnia")!!.id)
        assertEquals("Mydlarnia" to other.id, ledger.edited(expense, whole).expenses.getValue(expense.id).parts[0].let { it.merchant to it.merchantId })
    }

    @Test
    fun `keeps a Part at the Merchant that only the whole Expense had`() {
        val (ledger, expense) = withMydlarnia()
        val whole = newExpense(ledger.allAtMydlarnia(expense), "Anna", YESTERDAY_NOON)
        val before = ledger + ledger.decide(null, whole, YESTERDAY_NOON)

        assertEquals(listOf("Allegro", "Mydlarnia", ""), before.edited(whole, ledger.toDraft(expense)).merchantsOf(whole))
    }

    @Test
    fun `lets a Part go back to the Merchant of the whole Expense, also if that is the one it had`() {
        val (ledger, expense) = withMydlarnia()
        assertEquals(listOf("Mydlarnia", "", ""), ledger.edited(expense, ledger.allAtMydlarnia(expense)).merchantsOf(expense))
    }

    @Test
    fun `offers an Expense for money back from the Merchant of one of its Parts first`() {
        val (before, expense) = withMydlarnia()
        val ledger = before + ledgerWith(listOf(expense("5.00", TODAY)))

        assertEquals(expense.id, ledger.refundableExpenses("Mydlarnia", TODAY).first().id)
    }

    // ---- What Users do

    /** The Merchant Mydlarnia with the Category Kosmetyki, which only a Part of the Expense has. */
    private fun withMydlarnia(): Pair<Ledger, Expense> {
        val draft = ExpenseDraft("100", TODAY.minusDays(1), merchant = "Allegro", parts = listOf(draft("60", "kosmetyki", "Mydlarnia"), draft("40", "inne")))
        val ledger = ledgerOf().let { it + it.decide(null, newExpense(draft, "Anna", YESTERDAY_NOON), YESTERDAY_NOON) }
        return ledger to ledger.expenses.values.single()
    }

    /** The first Part of the [expense] was a present. */
    private fun Ledger.withPresent(expense: Expense) = toDraft(expense).let { it.copy(parts = listOf(it.parts[0].copy(categoryId = "prezenty"), it.parts[1])) }

    /** The whole [expense] is at the Merchant that only its first Part had, and the Part has none of its own. */
    private fun Ledger.allAtMydlarnia(expense: Expense): ExpenseDraft {
        val draft = toDraft(expense)
        val soap = draft.parts[0]
        return draft.copy(merchant = soap.merchant, merchantId = soap.merchantId).withPart(soap.copy(merchant = "", merchantId = null))
    }

    /** That of the whole [expense], and then those that its Parts have of their own. */
    private fun Ledger.merchantsOf(expense: Expense) = expenses.getValue(expense.id).run { listOf(merchant) + parts.map { it.merchant } }

    private fun draft(amount: String, categoryId: String?, merchant: String = "") = PartDraft(amount = amount, categoryId = categoryId, merchant = merchant)

    private fun Ledger.edit(before: Dated, draft: ExpenseDraft) = decide(before, newExpense(draft, "Anna", NOON), NOON)

    private fun Ledger.edited(before: Dated, draft: ExpenseDraft) = this + edit(before, draft)

    /** The Category of the next payment to [name], or null if it waits for a Review. */
    private fun Ledger.next(name: String) = (recognise(bankTransaction("7.00", name)) as Expense?)?.categoryId

    private fun Ledger.december(refundsCount: RefundsCount = RefundsCount.WithPurchase) = overview(Period.Month(YearMonth.from(TODAY)), refundsCount)

    /** What the Overview counts in each Category. */
    private fun Ledger.counted(refundsCount: RefundsCount = RefundsCount.WithPurchase): Map<String, String> =
        december(refundsCount).groups.flatMap { it.categories }.associate { it.category.id to it.total.toString() }
}
