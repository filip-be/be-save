package io.github.filipbe.besave.banks.importing

import io.github.filipbe.besave.FakeAccount
import io.github.filipbe.besave.FakeBanks
import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.Payment
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.bankAccount
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.BankConnections
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.missingnames.named
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.dismiss
import io.github.filipbe.besave.banks.startOn
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledgerOf
import io.github.filipbe.besave.merchants.addMerchant
import io.github.filipbe.besave.orders.Order
import io.github.filipbe.besave.orders.Seller
import io.github.filipbe.besave.transactions.manualentry.deleteExpense
import java.io.File
import java.time.Instant
import java.time.LocalDate
import kotlin.random.Random
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val FOOD = "zakupy-spozywcze"

/** The kinds of shops for what was imported before BeSave kept them. */
class KindsForOlderOnesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bank = FakeBanks()
    private val everyday = FakeAccount("Konto osobiste", "PL10000000000000000000000001")

    init {
        bank.accounts["ING"] = listOf(everyday)
    }

    @After
    fun stop() = bank.close()

    @Test
    fun `reads each account once more, and imports nothing twice`() = runTest {
        val phone = phoneFromBefore("Anna")
        val expense = phone.ledger.expenses.values.single()
        everyday.payments += Payment("7.00", "Nowy", "4", kindOfShop = "5812")

        phone.import()
        assertEquals(mapOf("Kiosk" to "5994", "Orlen" to "5541", "Nowy" to "5812", "Jan" to null), phone.kinds())
        assertEquals(expense, phone.ledger.expenses.values.single())
        assertEquals(3, phone.ledger.toReview.size)
        assertTrue("BeSave has these payments already", !phone.connections.access.connections.single().accounts.single().mayLackOlder)

        val readSoFar = bank.imports
        phone.import()
        assertEquals("Reads only what is new", readSoFar + 1, bank.imports)
    }

    @Test
    fun `imports as before if the bank refuses, and tries again`() = runTest {
        val phone = phoneFromBefore("Anna")
        everyday.payments += Payment("7.00", "Nowy", "4")
        bank.refuseLongAgo += "ING"
        bank.leaveOutOlder += "ING"

        assertTrue(phone.import().isEmpty())
        assertTrue("Nowy" in phone.kinds())
        assertNull(phone.kinds().getValue("Orlen"))

        val another = phoneFromBefore("Ben")
        bank.sessions.clear()
        bank.errors["ING"] = "ASPSP_ERROR"
        assertTrue(another.import().isEmpty()) // The session is over, and nothing else is said.
        assertTrue(another.connections.access.connections.single().accounts.none { it.hasKindsOfShops })
    }

    @Test
    fun `phones that fill in the same end up with the same Ledger`() = runTest {
        val (mine, theirs) = listOf(phoneFromBefore("Anna"), phoneFromBefore("Ben"))
        val before = mine.ledger + theirs.ledger
        for (phone in listOf(mine, theirs)) phone.import()

        assertEquals(before.bankTransactionVersions.size + 2, (mine.ledger + theirs.ledger).bankTransactionVersions.size)
    }

    @Test
    fun `leaves out what is not certain`() {
        val one = bankTransaction("10.00", "Kiosk", reference = "1")
        fun kindFor(old: BankTransaction, vararg reported: Reported) = ledgerOf(old).withKindsOfShops(old.bankAccountId, reported.asList()).singleOrNull()?.merchantCategoryCode

        assertEquals("5994", kindFor(one, one.reported("5994")))
        assertEquals("5994", kindFor(one, one.reported("5994").copy(reference = "changed")))
        assertEquals("5994", kindFor(one, one.reported("5994").copy(name = "")))
        assertEquals("5994", kindFor(one, one.reported("5994"), one.reported("5411").copy(name = "Orlen")))
        assertNull("The bank does not say", kindFor(one, one.reported(null)))
        assertNull("One reference for another shop", kindFor(one, one.reported("5411").copy(name = "Orlen")))
        assertNull("Two kinds", kindFor(one, one.reported("5994"), one.reported("5411")))
        assertNull("Another day", kindFor(one, one.reported("5994").copy(bookedOn = one.bookedOn.plusDays(1))))
        assertNull("Known already", kindFor(one.copy(merchantCategoryCode = "5411"), one.reported("5994")))
        assertNull("Nobody knows whether it is the same", kindFor(one.copy(name = "", reference = null), one.reported("5994").copy(name = "", reference = null)))
        assertNull("A User has dismissed it", kindFor(one.copy(dismissed = true), one.reported("5994")))
        assertTrue(ledgerOf(one).withKindsOfShops("another account", listOf(one.reported("5994"))).isEmpty())
    }

    /** One phone gets the name from the bank, while the other one knows whose account it is. Both count as saved at the same time. */
    @Test
    fun `leaves a Transaction alone that was made at the same time as a name`() {
        repeat(20) {
            val payment = bankTransaction("20.00", reference = "1", otherAccount = "123")
            val known = ledgerOf(payment) + Ledger(bankAccountVersions = setOf(bankAccount("Oszczędności", number = "123")))
            val merged = known + ledgerWith(known.recogniseWaiting() + payment.named("Kiosk"))

            val filled = merged + ledgerWith(merged.withKindsOfShops("account", listOf(payment.reported("5994"))))
            assertEquals(merged.ownTransfers, filled.ownTransfers)
        }
    }

    /** Also for what a bank books ahead, where everything counts as saved within a few milliseconds. */
    @Test
    fun `changes nothing that BeSave recognised or a User decided, whatever two phones do offline`() {
        repeat(1_500) { seed ->
            val random = Random(seed)
            val days = listOf(TODAY.minusDays(2), TODAY.plusDays(3))
            val payments = listOf("Kiosk", "", "Allegro").map { bankTransaction("20.00", it, day = days.random(random), reference = "of $it", otherAccount = "123".takeIf { random.nextInt(3) == 0 }) }
            val phones = MutableList(2) { ledgerOf(*payments.toTypedArray()) }
            var now = NOON

            fun Ledger.received(versions: Ledger) = (this + versions).let { it + ledgerWith(it.recogniseWaiting()) }
            fun Ledger.change(payment: BankTransaction): Ledger = when (random.nextInt(9)) {
                0 -> addMerchant(listOf(listOf("Kiosk", "Allegro", "Sprzedawca").random(random)), "Sklep", FOOD, "Anna", now)
                1 -> Ledger(bankAccountVersions = setOf(bankAccount("Oszczędności", number = "123")))
                2 -> toReview[payment.id]?.takeIf { it.name.isEmpty() }?.let { ledgerWith(listOf(it.named("Kiosk"))) } ?: Ledger()
                3 -> toReview[payment.id]?.let { decide(it, expense("20.00", by = "Anna"), now, onlyThis = random.nextBoolean()) } ?: Ledger()
                4 -> toReview[payment.id]?.let { dismiss(it, "Anna", now) } ?: Ledger()
                5 -> expenses[payment.id]?.let { deleteExpense(it, "Anna", now) } ?: Ledger()
                6 -> ledgerWith(listOf(order(payment, now)))
                else -> ledgerWith(withKindsOfShops("account", payments.map { it.reported("5994") })).also { filled ->
                    val after = received(filled)
                    assertEquals("$seed", listOf(expenses, ownTransfers, toReview.keys), listOf(after.expenses, after.ownTransfers, after.toReview.keys))
                }
            }
            repeat(10) {
                now = now.plusMillis(random.nextLong(2))
                val index = random.nextInt(2)
                phones[index] = phones[index].received(phones[index].change(payments.random(random)))
                if (random.nextInt(5) == 0) phones[index] = phones[index].received(phones[1 - index])
            }
            phones[0] = phones[0].received(phones[1])
            phones[1] = phones[1].received(phones[0])
            phones[0] = phones[0].received(phones[1])

            assertEquals("$seed", phones[0], phones[1])
            for (payment in payments) {
                val decision = phones[0].datedVersions.filter { it.id == payment.id && it.savedBy != BESAVE }.maxWithOrNull(latestLast) ?: continue
                assertEquals("$seed", decision, phones[0].datedVersions.filter { it.id == payment.id }.maxWith(latestLast))
            }
        }
    }

    private fun BankTransaction.reported(code: String?) =
        Reported(reference, direction, amount, currency, bookedOn, date, name, otherAccount, description, merchantCategoryCode = code)

    private fun order(payment: BankTransaction, at: Instant) = Order(
        id = payment.id,
        version = newId(),
        replaces = null,
        addedAt = payment.addedAt,
        sellers = listOf(Seller("Sprzedawca", payment.amount, emptyList())),
        refundOf = null,
        sources = setOf(newId()),
        savedBy = BESAVE,
        savedAt = at,
    )

    /** A phone that imported everything while BeSave did not keep the kinds of shops. */
    private suspend fun phoneFromBefore(user: String): Phone {
        everyday.payments.clear()
        val old = listOf(
            Payment("20.00", "Orlen", "1", bookedOn = TODAY.minusDays(200)),
            Payment("5.00", "Kiosk", "2", bookedOn = TODAY.minusDays(40)),
            Payment("60.00", "Jan", "3", otherAccount = "PL20000000000000000000000009"),
        )
        everyday.payments += old
        val phone = Phone(folder.newFolder())
        phone.connect(TODAY.minusDays(300), user)
        phone.ledger { addMerchant(listOf("Orlen"), "Orlen", "paliwo", user, NOON) }
        phone.import(NOON)
        phone.connections.change { access -> access.copy(connections = access.connections.map { bank -> bank.copy(accounts = bank.accounts.map { it.copy(hasKindsOfShops = false) }) }) }
        everyday.payments.clear()
        everyday.payments += old.zip(listOf("5541", "5994", null)) { payment, code -> payment.copy(kindOfShop = code) }
        return phone
    }

    private inner class Phone(phoneFolder: File) {
        private val phone = PhoneLedger(phoneFolder)
        private val banks = bank.on(phoneFolder)
        val connections = BankConnections(phoneFolder)
        val ledger get() = phone.ledger

        fun ledger(change: Ledger.() -> Ledger) = phone.change { it.change() }

        suspend fun connect(startsOn: LocalDate, user: String) {
            val redirect = bank.logInOn(banks.startLogin("ING", NOON))
            val connection = banks.finishLogin(banks.loginOf(redirect)!!, redirect, NOON)!!
            ledger { startOn(startsOn, user, NOON) }
            for (account in connection.accounts) banks.startImporting(account.id)
        }

        /** Usually long after the login. */
        suspend fun import(now: Instant = NOON.plusSeconds(7_200)): List<ImportFailure> {
            bank.today = TODAY
            banks.open()
            return banks.import(phone, now, TODAY).also { connections.open() }
        }

        fun kinds() = ledger.bankTransactions.values.associate { it.name to it.merchantCategoryCode }
    }
}
