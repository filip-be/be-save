package io.github.filipbe.besave.banks.reviewing

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.editExpense
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.income
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.toDraft
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.transactions
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReviewTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val payment = bankTransaction("45.00", "Kino Muza")

    // @id:banks/reviewing/decides-all-with-the-same-name
    @Test
    fun `decides all that wait with the same name and direction`() {
        val second = bankTransaction("30.00", "KINO MUZA")
        val third = bankTransaction("20.00", "Kino Muza")
        val moneyBack = bankTransaction("20.00", "Kino Muza", Direction.In)
        val withoutPLN = bankTransaction("20.00", "Kino Muza", currency = "XYZ", amountPLN = null)
        val ledger = ledgerOf(payment, second, third, moneyBack, withoutPLN)

        assertEquals(listOf(2, 2), listOf(Decision.Expense, Decision.OwnTransfer).map { ledger.alsoDecided(payment, it) })
        val decided = ledger + ledger.decide(payment, outing(), NOON)

        assertEquals(setOf(payment.id, second.id, third.id), decided.expenses.keys)
        assertEquals(setOf("wyjscia"), decided.expenses.values.map { it.categoryId }.toSet())
        assertEquals(setOf("45.00", "30.00", "20.00"), decided.expenses.values.map { it.amountPLN.toString() }.toSet())
        assertEquals(setOf(moneyBack.id, withoutPLN.id), decided.toReview.keys)
    }

    @Test
    fun `decides nameless ones one by one`() {
        val cash = bankTransaction("200.00")
        val fee = bankTransaction("5.00")
        val ledger = ledgerOf(cash, fee)

        assertEquals(setOf(fee.id), (ledger + ledger.decide(cash, ownTransfer(), NOON)).toReview.keys)
    }

    // @id:banks/reviewing/decides-payment-services-one-by-one
    @Test
    fun `decides payments through a Payment Service one by one`() {
        for (name in listOf("PayPro S.A.", "PAYU*ALLEGRO", "Grupa Tpay", "AMZN Mktp PL*1A2B3", "www.temu.com", "Vinted")) {
            val book = bankTransaction("45.00", name)
            val shoes = bankTransaction("200.00", name)
            val ledger = ledgerOf(book, shoes)

            assertEquals(setOf(shoes.id), (ledger + ledger.decide(book, expense("45.00", categoryId = "hobby"), NOON)).toReview.keys)
        }
    }

    @Test
    fun `changes only one Transaction when it was decided before`() {
        val decided = ledgerOf(payment).let { it + it.decide(payment, outing(), NOON) }
        val late = bankTransaction("30.00", "Kino Muza")
        val ledger = decided + ledgerWith(listOf(late))

        val changed = ledger + ledger.decide(ledger.expenses.getValue(payment.id), ownTransfer(), NOON)

        assertEquals(setOf(payment.id), changed.ownTransfers.keys)
        assertEquals(setOf(late.id), changed.toReview.keys)
    }

    @Test
    fun `finds the others at the Merchant that the User made of the bank's name, and none through a Payment Service`() {
        fun decided(name: String, categoryId: String, merchant: String = name): List<Dated> = bankTransaction("10.00", name)
            .let { listOf(it, expense("10.00", categoryId = categoryId, id = it.id).copy(merchant = merchant)) }
        val (sent, corrected) = decided("KINO MUZA 12", "wyjscia", merchant = "Kino Muza")
        val service = expense("10.00", categoryId = "hobby").copy(merchant = "PayU")
        val ledger = ledgerOf(
            sent, corrected, service,
            *decided("Kino Muza Bar", "restauracje").toTypedArray(),
            *decided("PayU", "wyjscia").toTypedArray(),
            expense("10.00", categoryId = "hobby"), expense("10.00", categoryId = "hobby").copy(merchant = "KINO MUZA"),
            income("10.00", payer = "Kino Muza"),
        )

        assertEquals(mapOf("hobby" to 1), ledger.othersLike(corrected as Expense).entries.associate { (category, others) -> category.id to others.size })
        assertTrue(ledger.othersLike(service).isEmpty())
        assertTrue(ledger.othersLike(expense("10.00")).isEmpty())
    }

    @Test
    fun `still gives the next one the name that the User corrected`() {
        val (earlier, other) = listOf("KINO MUZA", "Muza").map { expense("10.00", categoryId = "hobby").copy(merchant = it) }
        val waiting = ledgerOf(payment, earlier, other)
        val changed = waiting + waiting.decide(payment, outing().copy(merchant = "Muza"), NOON, othersFrom = setOf("hobby"))

        // Those at the Merchant that lost the name stay as they were.
        assertEquals(listOf("hobby", "wyjscia"), listOf(earlier, other).map { changed.expenses.getValue(it.id).categoryId })
        val next = changed.recognise(bankTransaction("20.00", "Kino Muza")) as Expense
        assertEquals("Muza" to "wyjscia", next.merchant to next.categoryId)
    }

    // @id:banks/reviewing/later-decision-wins
    @Test
    fun `lets the later decision win, whoever syncs first`() = runTest {
        for (mineFirst in listOf(true, false)) {
            for (dismisses in listOf(true, false)) {
                val (mine, theirs, syncAll) = twoPhonesWith(payment, mineFirst)
                mine.add(mine.ledger.decide(payment, outing(), NOON))
                val later = NOON.plusSeconds(1)
                theirs.add(
                    if (dismisses) theirs.ledger.dismiss(payment, "Ben", later) else theirs.ledger.decide(payment, ownTransfer("Ben"), later)
                )

                syncAll()

                for (phone in listOf(mine, theirs)) {
                    assertTrue(phone.ledger.toReview.isEmpty())
                    assertEquals(if (dismisses) emptySet() else setOf(payment.id), phone.ledger.ownTransfers.keys)
                    assertEquals(phone.ledger.ownTransfers.values.toList(), phone.ledger.transactions)
                }
            }
        }
    }

    @Test
    fun `agrees on a Review, a dismissal and an edit in any order`() {
        val waiting = ledgerOf(payment)
        val review = waiting.decide(payment, outing(), NOON)
        val decided = review.expenses(waiting)
        val edit = (waiting + review).editExpense(decided, decided.toDraft().copy(amount = "44"), "Anna", NOON.plusSeconds(2))
        val dismissal = waiting.dismiss(payment, "Ben", NOON.plusSeconds(1))

        val changes = listOf(review, dismissal, edit)
        for (first in changes) for (second in changes - first) for (third in changes - first - second) {
            val merged = listOf(first, second, third).fold(waiting, Ledger::plus)
            assertEquals("44.00", merged.transactions.single().amountPLN.toString())
            assertTrue(merged.toReview.isEmpty())
        }
    }

    @Test
    fun `puts a User's decision above a late import, even if the bank books ahead`() {
        val ahead = bankTransaction("45.00", "Kino Muza", day = TODAY.plusDays(3))
        assertTrue(ahead.savedAt > NOON)
        val mine = ledgerOf(ahead).let { it + it.decide(ahead, outing(), NOON) }
        val theirs = ledgerOf(ahead, expense("10.00", categoryId = "hobby").copy(merchant = "Kino Muza"))
        val recognised = theirs.recognise(ahead)!!

        assertEquals(BESAVE, recognised.savedBy)
        assertEquals("wyjscia", (mine + ledgerWith(listOf(recognised))).expenses.getValue(ahead.id).categoryId)
    }

    @Test
    fun `offers the Expenses at the same Merchant first, and none from later`() {
        val shoes = expense("200.00", TODAY.minusDays(20)).copy(merchant = "Zalando")
        val lunch = expense("30.00", TODAY.minusDays(9))
        val later = expense("99.00", TODAY).copy(merchant = "Zalando")

        assertEquals(listOf(shoes, lunch), ledgerOf(shoes, lunch, later).refundableExpenses("ZALANDO", TODAY.minusDays(1)))
    }

    @Test
    fun `offers only decisions that fit the direction`() {
        assertEquals(listOf(Decision.Expense, Decision.OwnTransfer), decisionsAbout(payment))
        assertEquals(
            listOf(Decision.Income, Decision.Refund, Decision.OwnTransfer),
            decisionsAbout(payment.copy(direction = Direction.In)),
        )
    }

    private fun outing() = expense("45.00", payment.date, "wyjscia").copy(merchant = "Kino Muza")

    private fun ownTransfer(by: String = "Anna") =
        newOwnTransfer(OwnTransferDraft("45", payment.date, ""), Direction.Out, by, NOON)

    private fun Ledger.expenses(waiting: Ledger): Expense = (waiting + this).expenses.values.single()

    private suspend fun twoPhonesWith(
        payment: BankTransaction,
        mineFirst: Boolean,
    ): Triple<PhoneLedger, PhoneLedger, suspend () -> Unit> {
        val remote = LocalFolder(folder.newFolder())
        val mine = PhoneLedger(folder.newFolder())
        val theirs = PhoneLedger(folder.newFolder())
        mine.add(ledgerWith(listOf(payment)))
        for (phone in listOf(mine, theirs)) sync(phone, remote)
        val order = if (mineFirst) listOf(mine, theirs, mine) else listOf(theirs, mine, theirs)
        return Triple(mine, theirs) { order.forEach { sync(it, remote) } }
    }
}
