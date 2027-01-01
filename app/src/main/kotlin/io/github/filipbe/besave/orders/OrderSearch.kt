@file:UseSerializers(InstantAsText::class)

package io.github.filipbe.besave.orders

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.InstantAsText
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.replace
import io.github.filipbe.besave.settings.triallog.TrialLog
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.json.Json

/** Without an import, BeSave looks again after this time. */
private val AGAIN_AFTER = Duration.ofHours(6)
private const val SHOPS = "shops"

/** A search in this phone's mailbox about one payment. */
@Serializable
data class Searched(
    val at: Instant,
    /** What Gmail calls the emails that it found and that are in no Order. */
    val emails: List<String> = emptyList(),
    /** Whether Allegro or a Payment Service wrote about it in a way that BeSave does not understand. */
    val isUnreadable: Boolean = false,
)

/** An email that a User may know more about. */
sealed interface FoundEmail {
    /** From Allegro or a Payment Service. Its [order] becomes the one of the payment if the User says so. */
    data class OfPayment(val service: String, val arrivedOn: LocalDate, val order: PaymentEmail, val source: String) : FoundEmail

    /** From anyone else, so it stays on this phone. [items] are empty unless it lists them for programs. [source] is that of the [Email]. */
    class OfShop(val from: String, val subject: String, val arrivedOn: LocalDate, val items: List<Item>, val text: String, val source: String) : FoundEmail
}

/** Finds out in this phone's mailbox what waiting payments were for. What it has searched for never becomes part of the Ledger. */
class OrderSearch(folder: File, private val phone: PhoneLedger, private val gmail: Gmail) {
    private val file = File(folder, "gmail-searches.json")

    /** By the id of the Bank Transaction, and then by who was asked about. */
    private var searches by mutableStateOf(emptyMap<String, Map<String, Searched>>())

    /** How many payments wait although Allegro or a Payment Service has written about them. */
    val unreadable get() = searches.count { (id, byKind) -> id in phone.ledger.toReview && byKind.values.any { it.isUnreadable } }

    /** Reads the file. Call it once, before anything else. */
    fun open() {
        if (file.exists()) searches = json.decodeFromString(file.readText())
    }

    /** Forgets the mailbox. */
    fun clear() {
        file.delete()
        searches = emptyMap()
    }

    /** Looks for the emails about what waits, also for those that it did not find lately if the User wants it to look [again]. */
    suspend fun run(now: Instant, again: Boolean) {
        change { all -> all.filterKeys { it in phone.ledger.toReview } }
        // Those of Allegro come last, because a Payment Notice can say that another payment went there too.
        repeat(2) {
            val waiting = phone.ledger.run { toReview.values.sortedBy { sendersAbout(it).singleOrNull()?.service == ALLEGRO } }
            for (bankTransaction in waiting) if (bankTransaction.id in phone.ledger.toReview) searchForOrder(bankTransaction, now, again)
        }
        for (bankTransaction in phone.ledger.run { toReview.values.filter(::needsShopEmail) }) {
            val days = bankTransaction.shopEmailDays
            if (bankTransaction.id !in phone.ledger.toReview || !isDue(bankTransaction, SHOPS, days, now, again)) continue
            val ids = gmail.search(searchText(bankTransaction.amount, days))
            TrialLog.shopEmails(bankTransaction, ids.size)
            remember(bankTransaction, SHOPS, Searched(now, ids))
        }
    }

    private suspend fun searchForOrder(bankTransaction: BankTransaction, now: Instant, again: Boolean) {
        val senders = phone.ledger.sendersAbout(bankTransaction)
        val kind = senders.joinToString { it.service }
        val days = bankTransaction.noticeDays
        if (senders.isEmpty() || !isDue(bankTransaction, kind, days, now, again)) return

        val ids = gmail.search(searchText(bankTransaction.amount, days, senders.joinToString(" OR ", "(", ")") { it.domain }))
        val sender = senders.singleOrNull()
        if (sender == null) TrialLog.emails(bankTransaction, sender, ids.size)
        // Without a name at the bank, only a User can tell. The emails are read once they are shown.
        val searched = if (sender == null) Searched(now, ids) else read(ids, bankTransaction, sender, now)
        remember(bankTransaction, kind, searched)
    }

    /** Saves the Order if there is no doubt about it. */
    private suspend fun read(ids: List<String>, bankTransaction: BankTransaction, sender: Sender, now: Instant): Searched {
        val used = phone.ledger.usedSources
        val emails = ids.mapNotNull { id -> gmail.read(id)?.let { id to it } }.filter { (_, email) -> email.isFrom(sender.domain) && email.source !in used }
        val contents = emails.map { (id, email) -> Triple(id, email, sender.read(email)) }
        val fitting = contents.filter { (_, _, content) -> content?.fits(bankTransaction) == true }
        val unreadable = contents.filter { (_, _, content) -> content == null }

        val content = fitting.firstOrNull()?.third ?: return Searched(now, unreadable.map { it.first }, isUnreadable = unreadable.isNotEmpty())
            .also { TrialLog.emails(bankTransaction, sender, ids.size, emails.size, unreadable.size) }
        // Several that say the same leave no doubt, and all belong to this payment.
        val isSure = fitting.all { it.third == content } && save(content, fitting.map { it.second }, bankTransaction, sender, now)
        TrialLog.emails(bankTransaction, sender, ids.size, emails.size, unreadable.size, isSure)
        return Searched(now, if (isSure) emptyList() else fitting.map { it.first })
    }

    /** Whether it was saved. A User or another phone may know better by now, or the [emails] may be about another payment. */
    private fun save(content: PaymentEmail, emails: List<Email>, bankTransaction: BankTransaction, sender: Sender, now: Instant): Boolean {
        val sources = emails.map { it.source }.toSet()
        var isSaved = false
        phone.change { ledger ->
            val waiting = ledger.toReview[bankTransaction.id]
            isSaved = waiting != null && sender in ledger.sendersAbout(waiting) &&
                sources.none { it in ledger.usedSources } && emails.none { ledger.fitsAnother(content, waiting, sender, it.arrivedOn) }
            if (isSaved) ledgerWith(listOf(ledger.orderFrom(content, sources, bankTransaction, BESAVE, now))) else Ledger()
        }
        return isSaved
    }

    /** Until the last of the [days] is over, another email can arrive. */
    private fun isDue(bankTransaction: BankTransaction, kind: String, days: ClosedRange<LocalDate>, now: Instant, again: Boolean): Boolean {
        val last = searches[bankTransaction.id]?.get(kind)?.at ?: return true
        val isFinished = last.atZone(POLAND).toLocalDate() > days.endInclusive
        // The phone's clock may have been ahead.
        return !isFinished && (again && last != now || last !in now - AGAIN_AFTER..now)
    }

    private fun remember(bankTransaction: BankTransaction, kind: String, searched: Searched) = change { all ->
        all + (bankTransaction.id to all[bankTransaction.id].orEmpty() + (kind to searched))
    }

    @Synchronized
    private fun change(edit: (Map<String, Map<String, Searched>>) -> Map<String, Map<String, Searched>>) {
        val changed = edit(searches)
        if (changed == searches) return
        replace(file, json.encodeToString(changed))
        searches = changed
    }

    /** What Gmail calls the emails that [emailsAbout] reads. */
    fun emailIdsAbout(bankTransaction: BankTransaction) = searches[bankTransaction.id].orEmpty().values.flatMap { it.emails }.distinct()

    /** Reads the emails that may be about a waiting [bankTransaction], one after the other. */
    fun emailsAbout(bankTransaction: BankTransaction): Flow<FoundEmail> = flow {
        for (id in emailIdsAbout(bankTransaction)) {
            gmail.read(id)?.let { phone.ledger.describe(it, bankTransaction) }?.let { emit(it) }
        }
    }
}

/** Null if it belongs to another payment, or if Gmail does not confirm that it is from whom it says. */
private fun Ledger.describe(email: Email, bankTransaction: BankTransaction): FoundEmail? {
    if (email.source in usedSources) return null
    val sender = SENDERS.find { email.claimsToBeFrom(it.domain) }
    if (sender != null && !email.isFrom(sender.domain)) return null
    val content = sender?.takeIf { mayBeAbout(bankTransaction, it) }?.read(email)
    if (content != null && content.fits(bankTransaction)) return FoundEmail.OfPayment(sender.service, email.arrivedOn, content, email.source)
    return FoundEmail.OfShop(
        from = email.from,
        subject = email.subject,
        arrivedOn = email.arrivedOn,
        items = structuredSellersIn(email).orEmpty().flatMap { it.items },
        text = readableText(email),
        source = email.source,
    )
}

private val json = Json { ignoreUnknownKeys = true }
