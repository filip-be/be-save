package io.github.filipbe.besave.banks.importing

import io.github.filipbe.besave.FakeAccount
import io.github.filipbe.besave.FakeBanks
import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.Payment
import io.github.filipbe.besave.TODAY
import io.github.filipbe.besave.banks.bankaccounts.nameBankAccount
import io.github.filipbe.besave.banks.reviewing.OwnTransferDraft
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.newOwnTransfer
import io.github.filipbe.besave.banks.startOn
import io.github.filipbe.besave.categories.retireCategory
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.income
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.overview.Period
import io.github.filipbe.besave.overview.RefundsCount
import io.github.filipbe.besave.overview.overview
import io.github.filipbe.besave.refund
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.bankAccountOf
import io.github.filipbe.besave.transactions.manualentry.deleteExpense
import io.github.filipbe.besave.transactions.manualentry.editExpense
import io.github.filipbe.besave.transactions.manualentry.toDraft
import io.github.filipbe.besave.transactions.transactions
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val MY_OTHER_ACCOUNT = "10000000000000000000000009"

/** Importing through the real clients, from made-up banks. */
class ImportingTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bank = FakeBanks()
    private val everyday = FakeAccount("Konto osobiste", "PL10000000000000000000000001")
    private val savings = FakeAccount("Konto oszczędnościowe", "PL10000000000000000000000002")
    private val mine by lazy { Phone("Anna") }
    private val remote by lazy { LocalFolder(folder.newFolder()) }

    init {
        bank.accounts["ING"] = listOf(everyday, savings)
    }

    @After
    fun stop() = bank.close()

    // @id:banks/importing/does-the-same-as-last-time
    @Test
    fun `handles a familiar name like last time`() = runTest {
        val before = TODAY.minusDays(9)
        val fuel = expense("200.00", before, "paliwo").copy(merchant = "Orlen")
        val salary = income("5000.00", before, "wynagrodzenie", payer = "Pracodawca")
        val exchange = newOwnTransfer(OwnTransferDraft("100", before, "Kantor"), Direction.Out, "Anna", NOON)
        mine.connect()
        mine.phone.add(ledgerWith(listOf(fuel, salary, exchange)))

        everyday.payments += Payment("180.00", "ORLEN", "1")
        everyday.payments += Payment("5100.00", "Pracodawca", "2", incoming = true)
        everyday.payments += Payment("300.00", "Kantor", "3")
        mine.import()

        val ledger = mine.phone.ledger
        assertEquals("paliwo", (ledger.imported("180.00") as Expense).categoryId)
        assertEquals("wynagrodzenie", ledger.incomes.getValue(ledger.imported("5100.00").id).categoryId)
        assertTrue(ledger.imported("300.00").id in ledger.ownTransfers)
        for (amount in listOf("180.00", "5100.00", "300.00")) {
            assertEquals("Codzienne", ledger.bankAccountOf(ledger.imported(amount))!!.name)
        }
        assertTrue(ledger.toReview.isEmpty())
    }

    // @id:banks/importing/latest-decision-counts
    @Test
    fun `follows a correction of an imported Expense`() = runTest {
        mine.connect()
        mine.phone.add(ledgerWith(listOf(expense("50.00", categoryId = "ubrania").copy(merchant = "Decathlon"))))
        everyday.payments += Payment("10.00", "Decathlon", "1")
        mine.import()

        val wrong = mine.phone.ledger.imported("10.00") as Expense
        assertEquals("ubrania", wrong.categoryId)
        mine.save { editExpense(wrong, wrong.toDraft().copy(categoryId = "hobby"), "Anna", NOON) }
        everyday.payments += Payment("20.00", "Decathlon", "2")
        mine.import()

        assertEquals("hobby", (mine.phone.ledger.imported("20.00") as Expense).categoryId)
    }

    // @id:banks/importing/latest-decision-counts
    @Test
    fun `remembers a corrected Merchant by the name the bank sends`() = runTest {
        mine.connect()
        everyday.payments += Payment("10.00", "BIEDRONKA 1234 WARSZAWA", "1")
        mine.import()
        mine.decide("10.00", expense("10.00", categoryId = "zakupy-spozywcze").copy(merchant = "Biedronka"))

        everyday.payments += Payment("20.00", "BIEDRONKA 1234 WARSZAWA", "2")
        mine.import()

        assertEquals("Biedronka", (mine.phone.ledger.imported("20.00") as Expense).merchant)
    }

    // @id:banks/importing/unfamiliar-waits-for-review
    @Test
    fun `leaves what it cannot decide to a Review`() = runTest {
        mine.connect()
        val jacket = expense("200.00").copy(merchant = "Zalando")
        val ticket = expense("4.40", categoryId = "bilety").copy(merchant = "MPK")
        mine.phone.add(ledgerWith(listOf(jacket, refund("50.00", of = jacket), ticket)))
        mine.phone.add(ledgerWith(listOf(expense("30.00").copy(merchant = "PayU S.A."))))
        mine.save { retireCategory(categories.getValue("bilety"), "Anna", NOON) }
        val before = mine.phone.ledger.thisYear()

        everyday.payments += Payment("45.00", "Kino Muza", "1")
        everyday.payments += Payment("4.40", "MPK", "2")
        everyday.payments += Payment("80.00", "Zalando", "3", incoming = true)
        everyday.payments += Payment("30.00", "PayU S.A.", "4")
        mine.import()

        assertEquals(setOf("Kino Muza", "MPK", "Zalando", "PayU S.A."), mine.phone.ledger.toReview.values.map { it.name }.toSet())
        assertEquals(before, mine.phone.ledger.thisYear())
    }

    // @id:banks/importing/transfer-between-bank-accounts
    @Test
    fun `sees money that moved between Bank Accounts`() = runTest {
        mine.connect()
        val before = mine.phone.ledger.thisYear()

        everyday.payments += Payment("500.00", "Anna", "1", otherAccount = "10 0000 0000 0000 0000 0000 0002")
        savings.payments += Payment("500.00", "Anna", "1", otherAccount = everyday.iban, incoming = true)
        mine.import()

        val transfers = mine.phone.ledger.ownTransfers.values
        assertEquals(listOf("500.00", "500.00"), transfers.map { it.amountPLN.toString() })
        assertEquals(setOf("Codzienne", "Oszczędności"), transfers.map { mine.phone.ledger.bankAccountOf(it)!!.name }.toSet())
        assertEquals(before, mine.phone.ledger.thisYear())
    }

    // @id:banks/importing/imports-each-once
    @Test
    fun `adds nothing twice`() = runTest {
        mine.connect()
        everyday.payments += Payment("12.00", "Piekarnia", "1")
        everyday.payments += Payment("12.00", "Piekarnia", "2")
        mine.import()
        val once = mine.phone.ledger

        mine.import()

        assertEquals(once, mine.phone.ledger)
        assertEquals(2, mine.phone.ledger.toReview.size)
    }

    // @id:banks/importing/changed-details-do-not-duplicate
    @Test
    fun `recognises a payment under a new number`() = runTest {
        mine.connect()
        everyday.payments += Payment("12.00", "Piekarnia", "old")
        mine.import()

        everyday.payments[0] = Payment("12.00", "Piekarnia", "new")
        repeat(2) { mine.import() }

        assertEquals(1, mine.phone.ledger.toReview.size)
    }

    // @id:banks/importing/corrected-day-does-not-duplicate
    @Test
    fun `recognises a payment on a corrected day, for as long as the bank reports it`() = runTest {
        mine.connect()
        everyday.payments += Payment("12.00", "Piekarnia", "1", bookedOn = TODAY.minusDays(3))
        mine.import()

        everyday.payments[0] = Payment("12.00", "Piekarnia", "1", bookedOn = TODAY)
        for (days in 0L..20) mine.import(NOON.plusSeconds(86_400 * days), TODAY.plusDays(days))

        assertEquals(TODAY.minusDays(3), mine.phone.ledger.toReview.values.single().bookedOn)
    }

    // @id:banks/importing/equal-payments-stay-separate
    @Test
    fun `keeps two equal payments, whatever the number of the first`() = runTest {
        for (numberOfFirst in listOf("old", "new")) {
            val phone = Phone("Anna").apply { connect() }
            everyday.payments.clear()
            everyday.payments += Payment("12.00", "Piekarnia", "old")
            phone.import()

            everyday.payments[0] = Payment("12.00", "Piekarnia", numberOfFirst)
            everyday.payments += Payment("12.00", "Piekarnia", "second")
            repeat(2) { phone.import() }

            assertEquals(numberOfFirst, 2, phone.phone.ledger.toReview.size)
        }
    }

    // @id:banks/importing/deleted-stays-deleted
    @Test
    fun `does not bring back what was deleted`() = runTest {
        mine.connect()
        mine.phone.add(ledgerWith(listOf(expense("50.00", categoryId = "paliwo").copy(merchant = "Orlen"))))
        everyday.payments += Payment("180.00", "Orlen", "1")
        mine.import()

        mine.save { deleteExpense(imported("180.00") as Expense, "Anna", NOON) }
        mine.import()

        assertEquals(listOf("50.00"), mine.phone.ledger.transactions.map { it.amountPLN.toString() })
        assertTrue(mine.phone.ledger.toReview.isEmpty())
    }

    // @id:banks/importing/edits-survive-another-users-import
    @Test
    fun `keeps an edit when another User imports the same later, also without having synced`() = runTest {
        for (syncsFirst in listOf(true, false)) {
            val remote = LocalFolder(folder.newFolder())
            val mine = Phone("Anna").apply { connect() }
            val theirs = Phone("Ben").apply { connect() }
            val fuel = expense("50.00", categoryId = "paliwo").copy(merchant = "Orlen")
            for (phone in listOf(mine, theirs)) phone.phone.add(ledgerWith(listOf(fuel)))
            everyday.payments.clear()
            everyday.payments += Payment("180.00", "Orlen", "1")

            mine.import()
            mine.save { (imported("180.00") as Expense).let { editExpense(it, it.toDraft().copy(categoryId = "podroze"), "Anna", NOON) } }
            sync(mine.phone, remote)
            if (syncsFirst) sync(theirs.phone, remote)
            theirs.import(NOON.plusSeconds(3600))
            for (phone in listOf(theirs, mine)) sync(phone.phone, remote)

            for (phone in listOf(mine, theirs)) {
                assertEquals("podroze", (phone.phone.ledger.imported("180.00") as Expense).categoryId)
                assertEquals(2, phone.phone.ledger.transactions.size)
            }
        }
    }

    // @id:banks/importing/ignores-pending
    @Test
    fun `waits until the bank books a payment`() = runTest {
        mine.connect()
        everyday.payments += Payment("12.00", "Piekarnia", "1", status = "PDNG")
        mine.import()
        assertTrue(mine.phone.ledger.bankTransactions.isEmpty())

        everyday.payments[0] = Payment("12.00", "Piekarnia", "1")
        mine.import()
        assertEquals(1, mine.phone.ledger.toReview.size)
    }

    // @id:banks/importing/converts-other-currencies
    @Test
    fun `converts with the last rate from before the day`() = runTest {
        val monday = LocalDate.parse("2026-11-16")
        bank.rates["EUR"] = mapOf(monday.minusDays(4) to "4.1000", monday.minusDays(3) to "4.2500", monday to "4.9000")
        mine.connect(startsOn = monday.withDayOfMonth(1))
        everyday.payments += Payment("20.00", "Hotel", "1", currency = "EUR", bookedOn = monday.plusDays(1), paidOn = monday)
        mine.import()

        val hotel = mine.phone.ledger.toReview.values.single()
        assertEquals("85.00", hotel.amountPLN.toString())
        assertEquals("20.00 EUR", "${hotel.amount} ${hotel.currency}")
    }

    // @id:banks/importing/one-bank-fails
    @Test
    fun `imports from the other banks when one fails, and catches up later`() = runTest {
        val shared = FakeAccount("Konto wspólne", "PL10000000000000000000000003")
        bank.accounts["Alior"] = listOf(shared)
        mine.connect()
        mine.connect("Alior")
        everyday.payments += Payment("1.00", "Kiosk", "1")
        shared.payments += Payment("2.00", "Kiosk", "2")

        bank.errors["ING"] = "ASPSP_ERROR"
        assertEquals(listOf("ING" to "Enable Banking answered 400 ASPSP_ERROR"), mine.import().map { it.bank to it.reason.message })
        assertEquals(listOf("2.00"), mine.phone.ledger.toReview.values.map { it.amount.toString() })

        bank.errors.clear()
        assertTrue(mine.import(NOON.plusSeconds(86_400 * 60), TODAY.plusDays(60)).isEmpty())
        assertEquals(setOf("1.00", "2.00"), mine.phone.ledger.toReview.values.map { it.amount.toString() }.toSet())
    }

    // @id:banks/importing/nameless-waits-for-review
    @Test
    fun `does not take one nameless payment for another`() = runTest {
        mine.connect()
        everyday.payments += Payment("200.00", reference = "1", text = listOf("Wypłata z bankomatu"))
        mine.import()
        mine.decideOwnTransfer("200.00")

        everyday.payments += Payment("5.00", reference = "2", text = listOf("Opłata za kartę"))
        mine.import()

        assertEquals(listOf("5.00"), mine.phone.ledger.toReview.values.map { it.amount.toString() })
    }

    // @id:banks/importing/recognises-own-account-number
    @Test
    fun `recognises an account that is not connected`() = runTest {
        mine.connect()
        everyday.payments += Payment("100.00", "Anna", "1", otherAccount = MY_OTHER_ACCOUNT)
        mine.import()
        mine.decideOwnTransfer("100.00")

        everyday.payments += Payment("150.00", reference = "2", otherAccount = "PL$MY_OTHER_ACCOUNT")
        mine.import()

        assertTrue(mine.phone.ledger.imported("150.00").id in mine.phone.ledger.ownTransfers)
    }

    @Test
    fun `does not go by the account number for an Expense, because a Payment Service shares its own`() = runTest {
        mine.connect()
        everyday.payments += Payment("100.00", "Teatr", "1", otherAccount = MY_OTHER_ACCOUNT)
        mine.import()
        mine.decide("100.00", expense("100.00"))

        everyday.payments += Payment("150.00", "Kino Muza", "2", otherAccount = MY_OTHER_ACCOUNT)
        mine.import()

        assertEquals("Kino Muza", mine.phone.ledger.toReview.values.single().name)
    }

    // @id:banks/importing/dated-when-paid
    @Test
    fun `dates a payment on the day it was made, if the bank says so`() = runTest {
        mine.connect()
        mine.phone.add(ledgerWith(listOf(expense("50.00", categoryId = "paliwo").copy(merchant = "Orlen"))))
        val booked = LocalDate.parse("2026-12-02")
        everyday.payments += Payment("1.00", "Orlen", "1", bookedOn = booked, paidOn = LocalDate.parse("2026-11-30"))
        everyday.payments += Payment("2.00", "Orlen", "2", bookedOn = booked)
        everyday.payments += Payment(
            "3.00", "Orlen", "3", bookedOn = booked, text = listOf("ORLEN POL 3,00 PLN 2026-11-30 123456------1234 JAN KOWALSKI"),
        )
        mine.import()

        assertEquals(LocalDate.parse("2026-11-30"), mine.phone.ledger.imported("1.00").date)
        assertEquals(booked, mine.phone.ledger.imported("2.00").date)
        assertEquals(LocalDate.parse("2026-11-30"), mine.phone.ledger.imported("3.00").date)
    }

    // @id:banks/importing/finds-the-name
    @Test
    fun `finds the name wherever the bank puts it`() = runTest {
        mine.connect()
        val card = "Transakcja kartą debetową"
        everyday.payments += Payment("1.00", reference = "1", address = listOf("Kino Muza, Poznań", "Polska"))
        everyday.payments += Payment("2.00", reference = "2", text = listOf(card, "$card, DUMPLINGS PL"))
        everyday.payments += Payment(
            "12.34", reference = "3", text = listOf("SHOP Z1234 K.1 POL 12,34 PLN 2026-12-02 123456------1234 JAN KOWALSKI POZNAN"),
        )
        everyday.payments += Payment("4.00", "Teatr", "4", address = listOf("ul. Długa 1"), text = listOf(card, "$card, TEATR PL"))
        mine.import()

        assertEquals(
            mapOf("1.00" to "Kino Muza, Poznań", "2.00" to "DUMPLINGS PL", "12.34" to "SHOP", "4.00" to "Teatr"),
            mine.phone.ledger.toReview.values.associate { it.amount.toString() to it.name },
        )
    }

    @Test
    fun `converts a payment dated ahead with the last known rate, and does not change it later`() = runTest {
        bank.rates["EUR"] = mapOf(TODAY.minusDays(1) to "4.2500")
        mine.connect()
        everyday.payments += Payment("20.00", "Hotel", "1", currency = "EUR", paidOn = TODAY.plusDays(5))
        everyday.payments += Payment("7.00", "Kiosk", "2")
        assertTrue(mine.import().isEmpty())
        val imported = mine.phone.ledger

        bank.rates["EUR"] = mapOf(TODAY.minusDays(1) to "4.2500", TODAY.plusDays(4) to "4.9000")
        mine.import(NOON.plusSeconds(86_400 * 6), TODAY.plusDays(6))

        assertEquals(imported, mine.phone.ledger)
        assertEquals(setOf("85.00", "7.00"), imported.toReview.values.map { it.amountPLN.toString() }.toSet())
    }

    // @id:banks/importing/currency-without-a-rate
    @Test
    fun `leaves a payment without a rate to a Review, even from a familiar Merchant`() = runTest {
        mine.connect()
        mine.phone.add(ledgerWith(listOf(expense("50.00", categoryId = "paliwo").copy(merchant = "Orlen"))))
        everyday.payments += Payment("7.00", "Orlen", "1", currency = "XYZ")
        everyday.payments += Payment("180.00", "Orlen", "2")
        mine.import()

        assertEquals("paliwo", (mine.phone.ledger.imported("180.00") as Expense).categoryId)
        assertEquals(null, mine.phone.ledger.toReview.values.single().amountPLN)
    }

    // @id:banks/importing/payment-without-a-day
    @Test
    fun `leaves out a payment without a day, says so, and imports it once it has one`() = runTest {
        mine.connect()
        everyday.payments += Payment("12.00", "Piekarnia", "1", bookedOn = null)
        everyday.payments += Payment("7.00", "Kiosk", "2")

        assertTrue(mine.import().single().reason is UndatedException)
        assertEquals(listOf("7.00"), mine.phone.ledger.toReview.values.map { it.amount.toString() })

        // Even if that takes long, and the day is a while ago.
        everyday.payments[0] = Payment("12.00", "Piekarnia", "1", bookedOn = TODAY)
        assertTrue(mine.import(NOON.plusSeconds(86_400 * 40), TODAY.plusDays(40)).isEmpty())
        assertEquals(2, mine.phone.ledger.toReview.size)
    }

    // @id:banks/importing/first-import-gets-everything
    @Test
    fun `gets everything since a Starting Date long ago, also from a bank that refuses such a day`() = runTest {
        everyday.payments += Payment("1.00", "Kiosk", "1", bookedOn = TODAY.minusDays(299))
        everyday.payments += Payment("2.00", "Kiosk", "2", bookedOn = TODAY.minusDays(301))
        for (refusing in listOf(emptySet(), setOf("ING"))) {
            bank.refuseLongAgo += refusing
            val phone = Phone("Anna").apply { connect(startsOn = TODAY.minusDays(300)) }
            assertTrue(phone.import().isEmpty())
            assertEquals(listOf("1.00"), phone.phone.ledger.toReview.values.map { it.amount.toString() })
            assertTrue(phone.banks.access.connections.single().accounts.none { it.mayLackOlder })
        }
    }

    // @id:banks/importing/older-may-be-missing
    @Test
    fun `reads a period again after a new login if the first one was too long ago`() = runTest {
        mine.connect(startsOn = TODAY.minusDays(300))
        everyday.payments += Payment("1.00", "Kiosk", "1", bookedOn = TODAY.minusDays(299))
        everyday.payments += Payment("2.00", "Kiosk", "2")
        val (tomorrow, later) = listOf(1L, 2L).map { NOON.plusSeconds(86_400 * it) to TODAY.plusDays(it) }
        fun mayLackOlder() = mine.banks.access.connections.single().accounts.first { it.name == everyday.name }.mayLackOlder

        bank.leaveOutOlder += "ING"
        for ((now, today) in listOf(tomorrow, later)) {
            mine.import(now, today)
            assertTrue(mayLackOlder())
        }
        assertEquals(1, mine.phone.ledger.toReview.size)

        bank.leaveOutOlder.clear()
        mine.connect(startsOn = TODAY.minusDays(300), now = later.first)
        mine.import(later.first, later.second)
        assertFalse(mayLackOlder())
        assertEquals(2, mine.phone.ledger.toReview.size)
    }

    @Test
    fun `reads as far back as the bank allows, the first time and after a long break`() = runTest {
        mine.connect(startsOn = TODAY.minusDays(300))
        everyday.payments += Payment("1.00", "Kiosk", "1", bookedOn = TODAY.minusDays(299))
        assertTrue(mine.import().isEmpty())

        everyday.payments += Payment("2.00", "Kiosk", "2", bookedOn = TODAY.plusDays(1))
        assertTrue(mine.import(NOON.plusSeconds(86_400 * 120), TODAY.plusDays(120)).isEmpty())
        assertEquals(setOf("1.00", "2.00"), mine.phone.ledger.toReview.values.map { it.amount.toString() }.toSet())
    }

    @Test
    fun `gives the bank the User's address, and imports without it if nobody knows it`() = runTest {
        mine.connect()
        everyday.payments += Payment("1.00", "Kiosk", "1")
        mine.import()
        assertEquals(setOf("203.0.113.7"), bank.addressesSeen)

        for (answer in listOf("<html>Log in to the Wi-Fi</html>", "")) {
            bank.addressesSeen.clear()
            bank.address = answer
            assertTrue(mine.import().isEmpty())
            assertEquals(setOf(null), bank.addressesSeen)
        }
        assertEquals(1, mine.phone.ledger.toReview.size)
    }

    @Test
    fun `goes on after the phone's clock was ahead`() = runTest {
        mine.connect()
        assertTrue(mine.import(NOON.plusSeconds(86_400 * 60), TODAY.plusDays(60)).isEmpty())
        everyday.payments += Payment("12.00", "Piekarnia", "1")

        assertTrue(mine.import().isEmpty())
        assertEquals(1, mine.phone.ledger.toReview.size)
    }

    // @id:banks/bank-accounts/changes-the-starting-date
    @Test
    fun `follows another User's change of the Starting Date`() = runTest {
        val (february, march, april) = (2..4).map { LocalDate.of(2026, it, 1) }
        val expected = mapOf(february to setOf("Kiosk 2026-02-01", "Kiosk 2026-03-01"), april to setOf("Kiosk 2026-03-01"))
        for ((day, names) in expected) {
            everyday.payments.clear()
            for (booked in listOf(february, march)) everyday.payments += Payment("1.00", "Kiosk $booked", "$booked", bookedOn = booked)
            val remote = LocalFolder(folder.newFolder())
            val phone = Phone("Anna").apply { connect(startsOn = march) }
            phone.import()
            sync(phone.phone, remote)

            val theirs = Phone("Ben").apply { sync(this.phone, remote) }
            theirs.save { startOn(day, "Ben", NOON.plusSeconds(1)) }
            for (each in listOf(theirs, phone)) sync(each.phone, remote)
            repeat(2) { phone.import() }

            assertEquals(names, phone.phone.ledger.toReview.values.map { it.name }.toSet())
            assertEquals(names.size, phone.phone.ledger.toReview.size)
        }
    }

    @Test
    fun `reads again what a later Starting Date had left out, once it is earlier again`() = runTest {
        mine.connect(startsOn = TODAY.minusDays(60))
        mine.import()
        everyday.payments += Payment("1.00", "Kiosk", "1", bookedOn = TODAY.plusDays(2))
        mine.save { startOn(TODAY.plusDays(20), "Anna", NOON.plusSeconds(1)) }
        mine.import(NOON.plusSeconds(86_400 * 20), TODAY.plusDays(20))
        mine.import(NOON.plusSeconds(86_400 * 40), TODAY.plusDays(40))
        assertTrue(mine.phone.ledger.toReview.isEmpty())

        mine.save { startOn(TODAY.minusDays(60), "Anna", NOON.plusSeconds(2)) }
        mine.import(NOON.plusSeconds(86_400 * 40), TODAY.plusDays(40))
        assertEquals(1, mine.phone.ledger.toReview.size)
    }

    @Test
    fun `imports only what was booked from the Starting Date on`() = runTest {
        mine.connect(startsOn = TODAY)
        // Paid on the Starting Date, but only the booking day counts.
        everyday.payments += Payment("1.00", "Kiosk", "1", bookedOn = TODAY.minusDays(1), paidOn = TODAY)
        everyday.payments += Payment("2.00", "Kiosk", "2", bookedOn = TODAY, paidOn = TODAY.minusDays(1))
        mine.import()

        assertEquals(listOf("2.00"), mine.phone.ledger.toReview.values.map { it.amount.toString() })
    }

    @Test
    fun `phones end up with the same Ledger, whoever imports and syncs first`() = runTest {
        everyday.payments += Payment("180.00", "Orlen", "1")
        repeat(2) { everyday.payments += Payment("45.00", "Kino Muza", null) }
        repeat(2) { everyday.payments += Payment("12.00", "Piekarnia", "2") }
        val decisions = listOf("paliwo", "podroze").map { expense("50.00", categoryId = it).copy(merchant = "Orlen") }

        val shown = listOf(listOf(0, 1, 0), listOf(1, 0, 1)).map { order ->
            val remote = LocalFolder(folder.newFolder())
            val phones = listOf(Phone("Anna"), Phone("Ben"))
            phones.zip(decisions).forEach { (phone, decision) ->
                phone.connect()
                phone.phone.add(ledgerWith(listOf(decision)))
            }
            // Offline, so each phone follows only the decision of its own User.
            for (index in order) phones[index].import()
            for (index in order) sync(phones[index].phone, remote)

            assertEquals(phones[0].phone.ledger, phones[1].phone.ledger)
            assertEquals(4, phones[0].phone.ledger.toReview.size)
            phones[0].phone.ledger.imported("180.00")
        }
        assertEquals(shown[0], shown[1])
    }

    // ---- What Users do

    /** A phone whose User is connected to banks. */
    private inner class Phone(val user: String) {
        private val phoneFolder = folder.newFolder()
        val phone = PhoneLedger(phoneFolder)
        val banks = bank.on(phoneFolder)

        suspend fun connect(name: String = "ING", startsOn: LocalDate = TODAY.withDayOfMonth(1), now: Instant = NOON) {
            val redirect = bank.logInOn(banks.startLogin(name, now))
            val connection = banks.finishLogin(banks.loginOf(redirect)!!, redirect, now)!!
            val names = mapOf(everyday.name to "Codzienne", savings.name to "Oszczędności")
            save { startOn(startsOn, user, NOON) }
            for (account in connection.accounts) {
                save { nameBankAccount(account, name, names[account.name] ?: account.name, user, NOON) }
                banks.startImporting(account.id)
            }
        }

        suspend fun import(now: Instant = NOON, today: LocalDate = TODAY): List<ImportFailure> {
            bank.today = today
            return banks.import(phone, now, today)
        }

        fun save(change: Ledger.() -> Ledger) = phone.add(phone.ledger.change())

        fun decide(amount: String, decision: Transaction) = save {
            decide(toReview.values.first { it.amount.toString() == amount }, decision, NOON)
        }

        fun decideOwnTransfer(amount: String) =
            decide(amount, newOwnTransfer(OwnTransferDraft(amount, TODAY, ""), Direction.Out, user, NOON))
    }

    private fun Ledger.imported(amount: String) =
        transactions.single { it.amountPLN.toString() == amount && it.id in bankTransactions }

    private fun Ledger.thisYear() = RefundsCount.entries.map { overview(Period.WholeYear(Year.from(TODAY)), it) }
}
