package io.github.filipbe.besave.banks.reviewing

import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.recognise
import io.github.filipbe.besave.categories.retireCategory
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.income
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.merchants.askAbout
import io.github.filipbe.besave.merchants.editMerchant
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.namesOf
import io.github.filipbe.besave.merchants.takeNameOut
import io.github.filipbe.besave.refund
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.transactions
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** One Review of all that waits from a new Merchant or Payer. */
class JointReviewTest {
    @get:Rule
    val folder = TemporaryFolder()

    // ---- What waits

    // @id:banks/reviewing/most-payments-first
    @Test
    fun `lists those with the most Bank Transactions first, and of equally many the newest`() {
        val ledger = ledgerOf(
            *payments("Kino Muza", 2), *payments("Piekarnia", 30), *payments("Pracodawca", 12, Direction.In),
            bankTransaction("1.00", "Teatr", day = TODAY.minusDays(9)), bankTransaction("1.00", "Hotel", day = TODAY.minusDays(3)),
        )

        assertEquals(
            listOf("Piekarnia" to 30, "Pracodawca" to 12, "Kino Muza" to 2, "Hotel" to 1, "Teatr" to 1),
            ledger.findReviews().joint.map { it.name to it.bankTransactions.size },
        )
        assertTrue(ledger.findReviews().single.isEmpty())
    }

    @Test
    fun `leaves to single Reviews what has no name or amount, always asks, or is money from a Merchant`() {
        val known = ledgerOf(expense("10.00").copy(merchant = "Zalando"))
        val single = listOf(
            bankTransaction("1.00"),
            bankTransaction("2.00", "Hotel", currency = "XYZ", amountPLN = null),
            bankTransaction("3.00", "PAYU*KINO"),
            bankTransaction("4.00", "ZALANDO", Direction.In),
            bankTransaction("5.00", "Decathlon", Direction.In, day = TODAY.minusMonths(1)),
        )
        val joint = listOf(bankTransaction("6.00", "DECATHLON"), bankTransaction("7.00", "Pracodawca", Direction.In), bankTransaction("8.00", "Pracodawca"))

        val reviews = (known + ledgerWith(single + joint.dropLast(1))).findReviews()
        assertEquals(joint.dropLast(1).toSet(), reviews.joint.flatMap { it.bankTransactions }.toSet())
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11)), reviews.single.keys.toList())
        assertEquals(single.toSet(), reviews.single.values.flatten().toSet())
        // Once the Users pay them too, money from them may be a Refund.
        assertEquals(setOf("DECATHLON", "Pracodawca"), (known + ledgerWith(single + joint)).findReviews().joint.map { it.name }.toSet())
    }

    @Test
    fun `reviews a Merchant with several names at once if it has no Category to give`() {
        val merchant = ledgerOf(*payments("ZABKA Z1", 1)).reviewed("zakupy-spozywcze").let { it + it.changeMerchant("ZABKA Z1", "Żabka") }
        val retired = merchant + merchant.retireCategory(merchant.categories.getValue("zakupy-spozywcze"), "Anna", NOON)
        val waiting = retired + ledgerWith(payments("ZABKA Z1", 2).asList())
        assertEquals("Żabka" to 2, waiting.findReviews().joint.single().let { it.name to it.bankTransactions.size })

        val reviewed = waiting.reviewed("inne", at = NOON.plusSeconds(5))
        assertEquals("inne", reviewed.next("ZABKA Z1")?.categoryId)
        assertEquals("Żabka", reviewed.merchantNamed("ZABKA Z1")?.name)
    }

    @Test
    fun `does not mix a name with the Merchant that it was taken out of`() {
        val start = ledgerOf(*payments("Orlen", 1)).reviewed("paliwo")
        val orlen = start.merchantNamed("Orlen")!!
        val two = start + ledgerWith(payments("ORLEN 2", 1).asList())
        val joined = two + two.decide(two.toReview.values.single(), expense("1.00", categoryId = "paliwo").copy(merchant = "Orlen", merchantId = orlen.id), NOON)
        val retired = joined + joined.takeNameOut("Orlen", "Anna", NOON) + joined.retireCategory(joined.categories.getValue("paliwo"), "Anna", NOON)

        assertEquals(2, (retired + ledgerWith((payments("Orlen", 1) + payments("ORLEN 2", 1)).asList())).findReviews().joint.map { it.id }.toSet().size)
    }

    // ---- All at once

    // @id:banks/reviewing/decides-all-with-the-same-name
    @Test
    fun `makes Expenses of all payments to a new Merchant, and of the next one`() {
        val ledger = ledgerOf(bankTransaction("45.00", "Kino Muza"), bankTransaction("30.00", "KINO MUZA"), bankTransaction("20.00", "Kino Muza"))
        assertEquals(3, ledger.findReviews().joint.single().bankTransactions.size)

        val reviewed = ledger.reviewed("wyjscia")

        assertEquals(mapOf("45.00" to "wyjscia", "30.00" to "wyjscia", "20.00" to "wyjscia"), reviewed.expenses.values.associate { "${it.amountPLN}" to it.categoryId })
        assertEquals(setOf(NOON), reviewed.expenses.values.map { it.savedAt }.toSet() + reviewed.merchantVersions.map { it.savedAt } + reviewed.merchantNameVersions.map { it.savedAt })
        assertEquals("wyjscia", reviewed.next("Kino Muza")?.categoryId)
    }

    // @id:banks/reviewing/reviews-a-payer
    @Test
    fun `makes Incomes or Own Transfers of all money from a new Payer, and of the next one`() {
        val salary = ledgerOf(*payments("Pracodawca", 3, Direction.In)).reviewed { income("1.00", payer = "Pracodawca") }
        assertEquals(List(3) { "wynagrodzenie" }, salary.incomes.values.map { it.categoryId })
        assertEquals("wynagrodzenie", (salary.recognise(bankTransaction("9.00", "Pracodawca", Direction.In)) as Income).categoryId)

        val moved = ledgerOf(*payments("Moje konto", 3, Direction.In)).reviewed { ownTransfer(Direction.In) }
        assertEquals(3, moved.ownTransfers.size)
        assertTrue(moved.recognise(bankTransaction("9.00", "Moje konto", Direction.In)) is OwnTransfer)
    }

    // @id:banks/reviewing/similar-names-together
    @Test
    fun `gives a new Merchant the similar names that the User ticks`() {
        val ledger = ledgerOf(*payments("ZABKA Z1", 2), *payments("ZABKA Z2", 1), *payments("Zabka Polska Fundacja", 1), *payments("Hotel", 1))
        val reviews = ledger.findReviews()
        val review = reviews.joint.first()
        val similar = reviews.similarTo(review)
        assertEquals(setOf("ZABKA Z2", "Zabka Polska Fundacja"), similar.map { it.name }.toSet())

        val alike = review.bankTransactions + similar.single { it.name == "ZABKA Z2" }.bankTransactions
        val reviewed = ledger + ledger.decide(alike[0], expense("1.00", categoryId = "zakupy-spozywcze").copy(merchant = "ZABKA Z1"), NOON, alike = alike - alike[0])

        assertEquals(alike.map { it.id }.toSet(), reviewed.expenses.keys)
        assertEquals(listOf("ZABKA Z1", "ZABKA Z2"), reviewed.namesOf(reviewed.merchantVersions.single()))
        for (name in listOf("ZABKA Z1", "ZABKA Z2")) assertEquals("zakupy-spozywcze", reviewed.next(name)?.categoryId)
        assertEquals(setOf("Zabka Polska Fundacja", "Hotel"), reviewed.findReviews().joint.map { it.name }.toSet())
    }

    @Test
    fun `gives similar names to a known Merchant for good, even if the Category is for only these payments`() {
        val known = ledgerOf(*payments("Żabka", 1)).reviewed("zakupy-spozywcze")
        val zabka = known.merchantNamed("Żabka")!!
        val waiting = payments("ZABKA Z1", 2) + payments("ZABKA Z2", 1)
        val start = known + ledgerWith(waiting.asList())
        val present = expense("1.00", categoryId = "prezenty").copy(merchant = "Żabka", merchantId = zabka.id)

        val reviewed = start + start.decide(waiting[0], present, NOON.plusSeconds(1), onlyThis = true, alike = waiting.drop(1))

        assertEquals(List(3) { "prezenty" to zabka.id }, waiting.map { reviewed.expenses.getValue(it.id).run { categoryId to merchantId } })
        for (name in listOf("ZABKA Z1", "ZABKA Z2")) assertEquals("zakupy-spozywcze" to zabka.id, reviewed.next(name)?.run { categoryId to merchantId })
    }

    @Test
    fun `decides one by one what the User wants to be asked about`() {
        val ledger = ledgerOf(*payments("EMPIK 1", 2), *payments("EMPIK 2", 1))
        val asking = ledger + ledger.askAbout(listOf("EMPIK 1", "EMPIK 2"), known = null, "Anna", NOON)

        assertEquals(listOf(3), asking.findReviews().single.values.map { it.size })
        assertTrue(asking.findReviews().joint.isEmpty())
        val merchant = asking.merchantVersions.single()
        assertEquals(listOf(true, null, "EMPIK 1"), listOf(merchant.alwaysAsk, merchant.categoryId, merchant.name))
        // The same for a new name of a Merchant that already asks.
        val more = asking + ledgerWith(payments("EMPIK 3", 2).asList())
        assertEquals(setOf("EMPIK 1", "EMPIK 2", "EMPIK 3"), (more + more.askAbout(listOf("EMPIK 3"), merchant, "Anna", NOON)).namesOf(merchant).toSet())
    }

    // ---- One separately

    // @id:banks/reviewing/decides-one-separately
    @Test
    fun `leaves one alone that was decided separately`() {
        val payments = payments("Decathlon", 3)
        val ledger = ledgerOf(*payments)
        val changes = mapOf(
            "prezenty" to ledger.decide(payments[1], expense("1.00", categoryId = "prezenty").copy(merchant = "Decathlon"), NOON, onlyThis = true),
            null to ledger.dismiss(payments[1], "Anna", NOON),
        )
        for ((category, change) in changes) {
            val separate = ledger + change
            assertEquals(2, separate.findReviews().joint.single().bankTransactions.size)

            val reviewed = separate.reviewed("hobby", at = NOON.plusSeconds(1))

            assertEquals(listOf("hobby", category, "hobby"), payments.map { reviewed.expenses[it.id]?.categoryId })
            assertTrue(reviewed.toReview.isEmpty())
            assertEquals("hobby", reviewed.next("Decathlon")?.categoryId)
        }
    }

    // @id:banks/reviewing/separate-decision-teaches-nothing
    @Test
    fun `lets the next payment wait with the others after a separate decision`() {
        val payments = payments("Decathlon", 3)
        for (decision in listOf(expense("1.00").copy(merchant = "Decathlon"), ownTransfer(Direction.Out))) {
            val phone = phoneWith(ledgerOf(*payments))
            phone.add(phone.ledger.decide(payments[0], decision, NOON, onlyThis = true))
            phone.add(ledgerWith(payments("Decathlon", 1).asList()))

            assertEquals(3, phone.ledger.findReviews().joint.single().bankTransactions.size)
        }
    }

    // ---- Money back

    // @id:banks/reviewing/money-back-one-by-one
    @Test
    fun `decides one Refund at a time, but all if the money from a Merchant is an Income or an Own Transfer`() {
        val jacket = expense("200.00", TODAY.minusDays(9)).copy(merchant = "Zalando")
        val money = payments("Zalando", 3, Direction.In)
        val ledger = ledgerOf(jacket, *money)
        assertEquals(money.toSet(), ledger.findReviews().single.values.flatten().toSet())
        val decisions = mapOf(refund("1.00", jacket) to 2, income("1.00", categoryId = "odsetki", payer = "Zalando") to 0, ownTransfer(Direction.In) to 0)

        for ((decision, stillWaiting) in decisions) {
            assertEquals(2 - stillWaiting, ledger.waitingLike(money[0], decisionIn(decision)).size)
            val phone = phoneWith(ledger)
            phone.add(phone.ledger.decide(money[0], decision, NOON))

            assertEquals(stillWaiting, phone.ledger.toReview.size)
            val decided = phone.ledger.transactions.filter { it.id in money.map(BankTransaction::id) }
            assertEquals(List(3 - stillWaiting) { decisionIn(decision) }, decided.map(::decisionIn))
            if (decision is Income) assertEquals(setOf("odsetki"), phone.ledger.incomes.values.map { it.categoryId }.toSet())
        }
    }

    // ---- Several phones

    // @id:banks/reviewing/settles-what-still-waits
    @Test
    fun `recognises what waits on another phone, but never against a User's decision`() = offline(ledgerOf()) { mine, theirs, syncAll ->
        val (waits, dismissed, present) = payments("Kino Muza", 3)
        mine.add(ledgerWith(listOf(waits, dismissed, present)))
        mine.add(mine.ledger.dismiss(dismissed, "Anna", NOON))
        mine.add(mine.ledger.decide(present, expense("1.00", categoryId = "prezenty").copy(merchant = "Kino Muza"), NOON, onlyThis = true))
        theirs.add(ledgerWith(payments("KINO MUZA", 2).asList()))
        theirs.add(theirs.ledger.review("wyjscia", NOON.plusSeconds(1)))

        syncAll()

        for (phone in listOf(mine, theirs)) {
            assertTrue(phone.ledger.toReview.isEmpty())
            assertEquals(listOf("wyjscia", null, "prezenty"), listOf(waits, dismissed, present).map { phone.ledger.expenses[it.id]?.categoryId })
            val recognised = phone.ledger.expenses.getValue(waits.id)
            assertEquals(BESAVE to waits.savedAt.plusMillis(1), recognised.savedBy to recognised.savedAt)
        }
    }

    // @id:banks/reviewing/later-decision-wins
    // @id:merchants/managing-merchants/same-new-name-offline
    @Test
    fun `follows the later of two Reviews of the same Merchant, in its payments and in the next ones`() {
        val shared = payments("ZABKA Z1", 3)
        val (other, onlyTheirs) = payments("ZABKA Z2", 1) to payments("ZABKA Z1", 1)
        for (mineIsLater in listOf(true, false)) offline(ledgerOf(*shared, *other)) { mine, theirs, syncAll ->
            val (myTime, theirTime) = listOf(NOON.plusSeconds(1), NOON).let { if (mineIsLater) it else it.reversed() }
            // I say that the other name belongs there too, and they decide one payment separately before.
            mine.add(mine.ledger.run { decide(shared[0], expense("1.00", categoryId = "inne").copy(merchant = "ZABKA Z1"), myTime, alike = (shared + other).asList()) })
            theirs.add(ledgerWith(onlyTheirs.asList()))
            theirs.add(theirs.ledger.decide(shared[2], expense("1.00", categoryId = "prezenty", by = "Ben").copy(merchant = "ZABKA Z1"), theirTime, onlyThis = true))
            val review = theirs.ledger.findReviews().joint.single { it.name == "ZABKA Z1" }
            theirs.add(theirs.ledger.review("hobby", theirTime, review))

            syncAll()

            for (ledger in listOf(mine.ledger, theirs.ledger)) {
                val category = if (mineIsLater) "inne" else "hobby"
                assertEquals(1, ledger.merchantVersions.map { it.id }.toSet().size)
                for (name in listOf("ZABKA Z1", "ZABKA Z2")) assertEquals(category, ledger.next(name)?.categoryId)
                assertEquals(listOf(category, category, if (mineIsLater) "inne" else "prezenty"), shared.map { ledger.expenses.getValue(it.id).categoryId })
                // Only one User decided about these.
                assertEquals("inne" to "hobby", ledger.expenses.getValue(other[0].id).categoryId to ledger.expenses.getValue(onlyTheirs[0].id).categoryId)
                assertTrue(ledger.toReview.isEmpty())
            }
        }
    }

    // ---- What Users do

    private fun payments(name: String, count: Int, direction: Direction = Direction.Out) =
        Array(count) { bankTransaction("${it + 1}.00", name, direction) }

    private fun ownTransfer(direction: Direction) = newOwnTransfer(OwnTransferDraft("1", TODAY, ""), direction, "Anna", NOON)

    /** Reviews the first one that waits, as the screen does. */
    private fun Ledger.review(categoryId: String, at: Instant, review: JointReview = findReviews().joint.first()): Ledger {
        val first = review.bankTransactions.first()
        return decide(first, expense("${first.amountPLN}", categoryId = categoryId).copy(merchant = review.name), at, alike = review.bankTransactions.drop(1))
    }

    private fun Ledger.reviewed(categoryId: String, at: Instant = NOON) = this + review(categoryId, at)

    private fun Ledger.reviewed(decision: () -> Transaction): Ledger {
        val bankTransactions = findReviews().joint.single().bankTransactions
        return this + decide(bankTransactions.first(), decision(), NOON, alike = bankTransactions.drop(1))
    }

    private fun Ledger.changeMerchant(bankName: String, name: String) =
        merchantNamed(bankName)!!.let { editMerchant(it, name, it.categoryId, it.alwaysAsk, "Anna", NOON) }

    private fun Ledger.next(name: String) = recognise(bankTransaction("7.00", name)) as Expense?

    private fun phoneWith(ledger: Ledger) = PhoneLedger(folder.newFolder()).also { it.add(ledger) }

    /** Two phones that have [start], and go offline until they sync, whoever is first. */
    private fun offline(start: Ledger, use: suspend (PhoneLedger, PhoneLedger, suspend () -> Unit) -> Unit) = runTest {
        for (mineFirst in listOf(true, false)) {
            val remote = LocalFolder(folder.newFolder())
            val phones = List(2) { phoneWith(start) }
            val order = if (mineFirst) phones else phones.reversed()
            use(phones[0], phones[1]) {
                for (phone in order + order) sync(phone, remote)
                assertNull(phones.find { it.ledger != phones[0].ledger })
            }
        }
    }
}
