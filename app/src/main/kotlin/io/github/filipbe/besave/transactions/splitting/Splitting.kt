package io.github.filipbe.besave.transactions.splitting

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.importing.merchantToPay
import io.github.filipbe.besave.banks.isSameName
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.merchantOf
import io.github.filipbe.besave.orders.partIdOf
import io.github.filipbe.besave.orders.sellersSharing
import io.github.filipbe.besave.transactions.AmountProblem
import io.github.filipbe.besave.transactions.CategoryMissing
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Part
import io.github.filipbe.besave.transactions.PartProblem
import io.github.filipbe.besave.transactions.PartsProblem
import io.github.filipbe.besave.transactions.Problem
import io.github.filipbe.besave.transactions.amountProblem
import io.github.filipbe.besave.transactions.manualentry.ExpenseDraft
import io.github.filipbe.besave.transactions.parseAmount
import io.github.filipbe.besave.transactions.refunds.refundsOf
import io.github.filipbe.besave.transactions.toLedgerAmount
import io.github.filipbe.besave.transactions.total
import java.io.Serializable
import java.math.BigDecimal

/** What a User filled in for a Part. Serializable, so that Android can restore a half-filled form. */
data class PartDraft(
    val id: String = newId(),
    val amount: String = "",
    val categoryId: String? = null,
    /** Empty if it is the one of the whole Expense. */
    val merchant: String = "",
    val note: String = "",
    /** Null if [merchant] is a new one. */
    val merchantId: String? = null,
) : Serializable

/** With what their Merchants are called now. */
fun Ledger.partDraftsOf(expense: Expense): List<PartDraft> =
    expense.parts.map {
        val merchantId = if (it.merchant.isBlank()) null else merchantOf(expense.shareOf(it))?.id
        PartDraft(it.id, it.amountPLN.toPlainString(), it.categoryId, ownMerchantName(expense, it), it.note, merchantId)
    }

/** One for each of the sellers who share a waiting payment, with the usual Category of those that BeSave knows. */
fun Ledger.partDraftsOf(bankTransaction: BankTransaction): List<PartDraft> = sellersSharing(bankTransaction).map { seller ->
    val merchant = merchantNamed(seller.name)
    val categoryId = merchantToPay(seller.name)?.categoryId
    PartDraft(partIdOf(bankTransaction.id, seller), seller.amountPLN.toPlainString(), categoryId, merchant?.name ?: seller.name, merchantId = merchant?.id)
}

/** The first Part begins with the Category that the User has picked for the whole Expense. */
fun ExpenseDraft.divided() = copy(parts = listOf(PartDraft(categoryId = categoryId), PartDraft()))

fun ExpenseDraft.withPart(part: PartDraft) = copy(parts = parts.map { if (it.id == part.id) part else it })

/** How much of the Expense is in no Part yet, or below zero if the Parts are too much. Null as long as its amount is no number. */
val ExpenseDraft.left: BigDecimal? get() = parseAmount(amount)?.let { it - parts.sumOf { part -> parseAmount(part.amount) ?: BigDecimal.ZERO } }

/** Everything that keeps the Parts from being saved, also in place of those of the [edited] Expense. */
fun Ledger.partsProblems(draft: ExpenseDraft, edited: Expense?): List<Problem> {
    val removed = edited?.parts.orEmpty().find { part -> draft.parts.none { it.id == part.id } && refundsOf(edited!!, part.id).isNotEmpty() }
    val left = draft.left ?: BigDecimal.ZERO
    val together = when {
        removed != null -> PartsProblem.RefundedOneRemoved(removed.amountPLN)
        draft.parts.size == 1 -> PartsProblem.OnlyOne
        draft.parts.isNotEmpty() && left.signum() != 0 -> PartsProblem.NotAddingUp(left)
        else -> null
    }
    return listOfNotNull(together) + draft.parts.flatMap { part ->
        listOfNotNull(amountProblem(part, edited), CategoryMissing.takeIf { part.categoryId == null }).map { PartProblem(part.id, it) }
    }
}

/** As for a whole Expense, only lowering it further is refused if it was refunded too much. */
private fun Ledger.amountProblem(draft: PartDraft, edited: Expense?): AmountProblem? {
    val amount = parseAmount(draft.amount)
    amountProblem(amount)?.let { return it }
    val before = edited?.parts?.find { it.id == draft.id }
    if (before == null || amount!! >= before.amountPLN) return null

    val refunded = refundsOf(edited, draft.id).total()
    return if (amount < refunded) AmountProblem.AlreadyRefunded(refunded) else null
}

/** The Part that the User filled in. It has no Merchant of its own if that is the one of the [whole] Expense, and not only called the same. */
fun PartDraft.toPart(whole: ExpenseDraft): Part {
    val isSame = isSameName(merchant, whole.merchant) && (merchantId == null || merchantId == whole.merchantId)
    val own = if (isSame) "" else merchant.trim()
    return Part(id, parseAmount(amount)!!.toLedgerAmount(), categoryId!!, own, note.trim(), merchantId.takeIf { own.isNotEmpty() })
}

/** Money back of a Part's [amount] is probably for that Part. Null if it is probably for the whole [expense]. */
fun Ledger.suggestedPart(expense: Expense, amount: BigDecimal?): Part? =
    expense.parts.find { amount != null && it.amountPLN.compareTo(amount) == 0 && refundsOf(expense, it.id).isEmpty() }
