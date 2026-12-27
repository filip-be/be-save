package io.github.filipbe.besave.banks.importing

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.isPaymentService
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.idFrom
import io.github.filipbe.besave.ledger.latestLast
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.categoryOf
import io.github.filipbe.besave.transactions.otherSideOf
import io.github.filipbe.besave.transactions.transactions
import java.time.Instant

/** What BeSave makes of a new [bankTransaction] by itself, or null if it has to wait for a Review. */
fun Ledger.recognise(bankTransaction: BankTransaction): Transaction? {
    val savedAt = bankTransaction.savedAt.plusMillis(1)
    val isBetweenBankAccounts = bankTransaction.otherAccount != null &&
        bankAccounts.values.any { it.number == bankTransaction.otherAccount }
    if (isBetweenBankAccounts) return bankTransaction.toOwnTransfer(BESAVE, savedAt)

    if (isPaymentService(bankTransaction.name)) return null
    return lastDecisionLike(bankTransaction)
        ?.takeUnless { categoryOf(it)?.retired == true }
        ?.let { bankTransaction.decidedLike(it, BESAVE, savedAt) }
}

/**
 * The Users' latest decision about the same name, or an Own Transfer about the same account number. Only those go by
 * the number, because a Payment Service uses one account for many Merchants, whose names it may give.
 */
private fun Ledger.lastDecisionLike(new: BankTransaction): Transaction? {
    val decisions = transactions.filter { it.savedBy != BESAVE && it.direction == new.direction }
    val aboutName = decisions.filter { isSameName(nameAtTheBank(it), new.name) }
    val aboutNumber = decisions.filter { new.otherAccount != null && bankTransactions[it.id]?.otherAccount == new.otherAccount }
    return listOfNotNull(
        aboutName.maxWithOrNull(latestLast),
        aboutNumber.maxWithOrNull(latestLast) as? OwnTransfer,
    ).maxWithOrNull(latestLast)
}

/** The User may have corrected the name, but the bank will send the same one again. */
fun Ledger.nameAtTheBank(transaction: Transaction) =
    bankTransactions[transaction.id]?.name ?: otherSideOf(transaction)

/**
 * The same decision about another Bank Transaction, or null if a User has to make it. Every phone that decides
 * the same saves the same version.
 */
fun BankTransaction.decidedLike(earlier: Transaction, savedBy: String, savedAt: Instant): Transaction? {
    val amountPLN = amountPLN ?: return null
    return when (earlier) {
        is Expense -> Expense(
            id = id,
            version = idFrom(version, "expense", earlier.categoryId, earlier.merchant, savedBy, savedAt),
            replaces = version,
            addedAt = addedAt,
            amountPLN = amountPLN,
            date = date,
            categoryId = earlier.categoryId,
            merchant = earlier.merchant,
            note = "",
            savedBy = savedBy,
            savedAt = savedAt,
            deleted = false,
        )

        is Income -> Income(
            id = id,
            version = idFrom(version, "income", earlier.categoryId, earlier.payer, savedBy, savedAt),
            replaces = version,
            addedAt = addedAt,
            amountPLN = amountPLN,
            date = date,
            categoryId = earlier.categoryId,
            payer = earlier.payer,
            note = "",
            savedBy = savedBy,
            savedAt = savedAt,
            deleted = false,
        )

        is OwnTransfer -> toOwnTransfer(savedBy, savedAt)

        // It belongs to one Expense, which only a User can tell.
        is Refund -> null
    }
}

private fun BankTransaction.toOwnTransfer(savedBy: String, savedAt: Instant): OwnTransfer? {
    return OwnTransfer(
        id = id,
        version = idFrom(version, "own transfer", savedBy, savedAt),
        replaces = version,
        addedAt = addedAt,
        amountPLN = amountPLN ?: return null,
        date = date,
        direction = direction,
        otherSide = name,
        savedBy = savedBy,
        savedAt = savedAt,
        deleted = false,
    )
}
