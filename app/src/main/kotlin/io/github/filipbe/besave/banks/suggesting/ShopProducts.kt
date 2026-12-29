package io.github.filipbe.besave.banks.suggesting

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.replace
import io.github.filipbe.besave.merchants.nameId
import io.github.filipbe.besave.orders.FoundEmail
import io.github.filipbe.besave.orders.Item
import io.github.filipbe.besave.orders.OrderSearch
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.orders.needsShopEmail
import io.github.filipbe.besave.orders.saysWhatWasBought
import io.github.filipbe.besave.orders.withoutContacts
import io.github.filipbe.besave.settings.triallog.TrialLog
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Next to the email of the shop, there can be a Payment Notice. Among more, nobody could tell which is the right one. The privacy policy names it. */
const val MOST_EMAILS = 3

/** One email is enough to see what a shop sells, and three without products say that it does not write about them. */
private const val MOST_PAYMENTS = 3

/** Products come early in an email, and each line takes the model some seconds. */
private const val MOST_LINES = 40

/** What the emails about one payment say. */
@Serializable
data class FoundProducts(
    /** What Gmail calls the [emails] that BeSave has read. */
    val emails: List<String>,
    /** See [FoundEmail.OfShop.source]. Null if it found no products. */
    val source: String? = null,
    val items: List<Item> = emptyList(),
)

/** Lets the model find out from the emails of shops in this phone's mailbox what was bought. Only this phone keeps it. */
class ShopProducts(folder: File, private val phone: PhoneLedger, private val search: OrderSearch, private val model: DecisionModel) {
    private val file = File(folder, "shop-products.json")

    /** By the ids of the Bank Transactions. */
    var found by mutableStateOf(emptyMap<String, FoundProducts>())
        private set

    private var isGmailSilent = false

    /** Reads the file. Call it once, before anything else. */
    fun open() {
        found = try {
            if (file.exists()) Json.decodeFromString(file.readText()) else emptyMap()
        } catch (_: IOException) {
            emptyMap()
        } catch (_: IllegalArgumentException) {
            emptyMap() // The emails are still there.
        }
    }

    fun clear() {
        file.delete()
        found = emptyMap()
    }

    /** Forgets what no longer waits, and asks Gmail again if it did not answer the last time. */
    fun begin() {
        isGmailSilent = false
        change(found.filterKeys { it in phone.ledger.toReview })
    }

    /** What was bought with the payments that wait, by their ids. */
    fun items(): Map<String, List<Item>> = clearEmails().filter { (id, emails) -> found[id]?.emails == emails }
        .mapValues { (id) -> found.getValue(id).items }.filterValues { it.isNotEmpty() }

    /** What an [email] about a [bankTransaction] says that was bought, as far as this phone knows. */
    fun productsIn(email: FoundEmail.OfShop, bankTransaction: BankTransaction): List<Item> =
        email.items.ifEmpty { found[bankTransaction.id]?.takeIf { it.source == email.source }?.items.orEmpty() }

    /** What Gmail calls the emails about each payment that waits. One that can just as well be about a payment to someone else says nothing. */
    fun clearEmails(): Map<String, List<String>> {
        val ledger = phone.ledger
        val emails = ledger.toReview.values.associateWith(search::emailIdsAbout).filterValues { it.isNotEmpty() }
        val payees = emails.flatMap { (payment, ids) -> ids.map { it to nameId(ledger.nameOf(payment)) } }.groupBy({ it.first }, { it.second })
        return emails.filterValues { ids -> ids.size <= MOST_EMAILS && ids.all { payees.getValue(it).distinct().size == 1 } }.mapKeys { (payment) -> payment.id }
    }

    /** The next one of the [bankTransactions] to look for products about, among those with [clearEmails]. Null if there is none, or if the products are known. */
    fun unreadIn(bankTransactions: List<BankTransaction>, clearEmails: Map<String, List<String>>): BankTransaction? {
        val ledger = phone.ledger
        if (isGmailSilent || bankTransactions.any { found[it.id]?.source != null || ledger.orders[it.id]?.saysWhatWasBought == true }) return null
        val (read, unread) = bankTransactions.filter { it.id in clearEmails && ledger.needsShopEmail(it) }.partition { found[it.id]?.emails == clearEmails[it.id] }
        return if (read.size < MOST_PAYMENTS) unread.firstOrNull() else null
    }

    /** Reads the emails about it. If those of several shops fit, BeSave uses none of them. */
    suspend fun lookInto(bankTransaction: BankTransaction) {
        val ids = search.emailIdsAbout(bankTransaction)
        val email = try {
            search.emailsAbout(bankTransaction).filterIsInstance<FoundEmail.OfShop>().toList().singleOrNull()
        } catch (_: IOException) {
            isGmailSilent = true
            return
        }
        val items = email?.run { items.ifEmpty { productsIn(text) } }.orEmpty()
        TrialLog.products(bankTransaction, ids.size, items.size)
        change(found + (bankTransaction.id to FoundProducts(ids, email?.source.takeIf { items.isNotEmpty() }, items)))
    }

    private suspend fun productsIn(text: String): List<Item> = linesWithPrice(text).distinct().take(MOST_LINES)
        .filter { line -> model.answer(isProduct(line)).first().first }
        .map { Item(withoutContacts(it)) }

    private fun change(changed: Map<String, FoundProducts>) {
        if (changed == found) return
        replace(file, Json.encodeToString(changed))
        found = changed
    }
}
