package io.github.filipbe.besave.banks.bankaccounts

import io.github.filipbe.besave.banks.BankAccount
import io.github.filipbe.besave.banks.ConnectedAccount
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What a User filled in for an account to import from. Serializable, so that Android can restore a half-filled form. */
data class AccountChoice(val accountId: String, val name: String, val startsOn: LocalDate, val chosen: Boolean = false) : Serializable

/** Another User may have connected and named the same account already. */
fun Ledger.choiceOf(account: ConnectedAccount, today: LocalDate) =
    AccountChoice(account.id, bankAccounts[account.id]?.name ?: account.name, startsOn = today.withDayOfMonth(1))

fun canImport(choices: List<AccountChoice>, today: LocalDate): Boolean {
    val chosen = choices.filter { it.chosen }
    return chosen.isNotEmpty() && chosen.none { it.name.isBlank() || it.startsOn > today }
}

// Each function returns the new version, to be added to the Ledger.

/** Adds the Bank Account called [name], or renames the one that another User has added. */
fun Ledger.nameBankAccount(account: ConnectedAccount, bank: String, name: String, user: String, now: Instant): Ledger {
    bankAccounts[account.id]?.let { return renameBankAccount(it, name, user, now) }
    return Ledger(
        bankAccountVersions = setOf(
            BankAccount(account.id, newId(), replaces = null, bank, name.trim(), account.number, user, now.truncatedTo(ChronoUnit.MILLIS))
        )
    )
}

/** Returns nothing new if the name stays the same. */
fun Ledger.renameBankAccount(bankAccount: BankAccount, name: String, user: String, now: Instant): Ledger {
    if (name.trim() == bankAccount.name) return Ledger()
    return Ledger(
        bankAccountVersions = setOf(
            bankAccount.copy(
                version = newId(),
                replaces = bankAccount.version,
                name = name.trim(),
                savedBy = user,
                savedAt = bankAccountVersions.nextSavedAt(bankAccount.id, now),
            )
        )
    )
}
