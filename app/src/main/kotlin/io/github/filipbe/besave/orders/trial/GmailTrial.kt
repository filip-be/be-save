package io.github.filipbe.besave.orders.trial

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.paymentServiceIn
import io.github.filipbe.besave.orders.Gmail
import io.github.filipbe.besave.orders.GmailState
import io.github.filipbe.besave.orders.searchText
import io.github.filipbe.besave.transactions.Direction
import io.github.filipbe.besave.transactions.PLN
import java.io.IOException
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

// Everything in this package is a trial, which goes away once BeSave finds Orders.

/** Whose emails are about payments, by the Payment Service that the bank names. */
private val SENDERS = mapOf(
    "Allegro" to "allegro.pl",
    "PayU" to "payu.com",
    "Przelewy24" to "przelewy24.pl",
    "Tpay" to "tpay.com",
    "Autopay" to "autopay.pl",
)

/** Waiting Bank Transactions that BeSave looks for in the same way. Without a [service], anyone can have written. */
data class Kind(val service: String?, val direction: Direction) {
    /** The days on which docs/orders/finding-orders.md expects an email. Day 0 is the day of the payment. */
    val expected = when {
        direction == Direction.In -> -14..1
        service == null -> -3..14
        else -> -3..1
    }

    /** Longer, to see whether the expected days are right. */
    val searched = if (direction == Direction.In) -30..7 else -7..30
}

/** What was found for one Bank Transaction. */
data class Found(
    val kind: Kind,
    /** The day of each email, counted from the day of the payment. */
    val days: List<Int>,
    /** How many more emails there are from senders that only have the service's name, maybe at a domain missing in [SENDERS]. */
    val fromOthers: Int,
)

data class EmailCount(
    val kind: Kind,
    /** How many Bank Transactions got no email on the expected days, one or several. */
    val none: Int,
    val one: Int,
    val several: Int,
    /** How many emails there are on each of the searched days. */
    val emailsByDay: Map<Int, Int>,
    val fromOthers: Int,
)

suspend fun Gmail.findEmailsFor(bankTransaction: BankTransaction): Found {
    val service = paymentServiceIn(bankTransaction.name)?.takeIf { it in SENDERS }
    val kind = Kind(service, bankTransaction.direction)
    val paidOn = bankTransaction.date
    val days = paidOn.plusDays(kind.searched.first.toLong())..paidOn.plusDays(kind.searched.last.toLong())
    val emails = search(searchText(bankTransaction.amount, days, SENDERS[service]))
    val fromAnyNamedSo = if (service == null) emptyList() else search(searchText(bankTransaction.amount, days, service.lowercase()))
    return Found(
        kind = kind,
        days = emails.map { ChronoUnit.DAYS.between(paidOn, arrivedOn(it)).toInt() },
        fromOthers = fromAnyNamedSo.count { it !in emails },
    )
}

/** Allegro and the services come first, each with money that went out before money that came in. */
fun count(found: List<Found>): List<EmailCount> = found.groupBy { it.kind }.map { (kind, all) ->
    val expected = all.map { one -> one.days.count { it in kind.expected } }
    EmailCount(
        kind = kind,
        none = expected.count { it == 0 },
        one = expected.count { it == 1 },
        several = expected.count { it > 1 },
        emailsByDay = all.flatMap { it.days }.groupingBy { it }.eachCount().toSortedMap(),
        fromOthers = all.sumOf { it.fromOthers },
    )
}.sortedWith(compareBy({ it.kind.service == null }, { it.kind.service }, { it.kind.direction == Direction.In }))

/** Searches Gmail for everything that waits. It goes on while the phone is turned or locked, and saves nothing. */
class GmailTrial(private val gmail: Gmail) : ViewModel() {
    private var bankTransactions = emptyList<BankTransaction>()
    private var search: Job? = null

    /** How many will be searched for. */
    var total by mutableIntStateOf(0)
        private set

    /** Holds only finished searches, so that one that failed does not count as no email. */
    var found by mutableStateOf(emptyList<Found>())
        private set

    var running by mutableStateOf(false)
        private set

    /** What stopped the last search, or null. */
    var problem by mutableStateOf<IOException?>(null)
        private set

    init {
        // The next account can be another one, also after the permission ended, and mailboxes must not be mixed.
        viewModelScope.launch {
            snapshotFlow { gmail.state }.drop(1).filter { it != GmailState.Ended }.collect { reset() }
        }
    }

    private fun reset() {
        search?.cancel()
        bankTransactions = emptyList()
        total = 0
        found = emptyList()
        problem = null
        running = false
    }

    /** Starts from the beginning, or goes on after a [problem]. */
    fun search(waiting: Collection<BankTransaction>) {
        if (running) return
        if (problem == null) {
            bankTransactions = waiting.filter { it.currency == PLN }
            total = bankTransactions.size
            found = emptyList()
        }
        problem = null
        running = true
        search = viewModelScope.launch {
            try {
                for (bankTransaction in bankTransactions.drop(found.size)) found += gmail.findEmailsFor(bankTransaction)
            } catch (e: IOException) {
                ensureActive()
                problem = e
            }
            running = false
        }
    }
}
