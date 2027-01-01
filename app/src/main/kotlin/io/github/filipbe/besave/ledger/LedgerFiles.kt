package io.github.filipbe.besave.ledger

import java.io.IOException
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Raise it when the files get details that earlier versions of the app would drop. */
private const val FORMAT_VERSION = 6
private const val CATEGORIES_FILE = "categories.json"
private const val MERCHANTS_FILE = "merchants.json"
private const val BANK_ACCOUNTS_FILE = "bank-accounts.json"
private val LEDGER_FILE = Regex("""categories\.json|merchants\.json|bank-accounts\.json|transactions-\d{4}-\d{2}\.json""")

/** Another User has a newer version of the app, whose files this one would damage. */
class UpdateNeededException : IOException("The app has to be updated")

fun isLedgerFile(name: String) = LEDGER_FILE.matches(name)

/** The Ledger split into its files. The Starting Date is with the Bank Accounts. Categories, Merchants and Bank Accounts come first, because Transactions need them. An Order is with its Bank Transaction. */
fun Ledger.files(): Map<String, Ledger> {
    val categories = mapOf(CATEGORIES_FILE to Ledger(groupVersions, categoryVersions))
    val merchants = mapOf(MERCHANTS_FILE to Ledger(merchantVersions = merchantVersions, merchantNameVersions = merchantNameVersions))
    val bankAccounts = mapOf(BANK_ACCOUNTS_FILE to Ledger(bankAccountVersions = bankAccountVersions, startingDateVersions = startingDateVersions))
    return categories +
        (merchants + bankAccounts).filterValues { it.size > 0 } +
        (datedVersions + orderVersions).groupBy(::fileOf).mapValues { (_, versions) -> ledgerWith(versions) }
}

/** All versions of a Transaction share [Dated.addedAt], so it never moves to another file. */
private fun fileOf(version: Dated): String {
    val month = version.addedAt.atOffset(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("uuuu-MM"))
    return "transactions-$month.json"
}

fun Ledger.toJson(): String {
    val formatVersion = "formatVersion" to JsonPrimitive(FORMAT_VERSION)
    return JsonObject(mapOf(formatVersion) + Json.encodeToJsonElement(this).jsonObject).toString()
}

fun ledgerFrom(json: String): Ledger = try {
    val file = Json.parseToJsonElement(json).jsonObject
    if (file.getValue("formatVersion").jsonPrimitive.int > FORMAT_VERSION) throw UpdateNeededException()
    Json.decodeFromJsonElement(JsonObject(file - "formatVersion"))
} catch (e: RuntimeException) {
    throw IOException("A file of the Ledger is damaged", e)
}
