package io.github.filipbe.besave.banks.suggesting.trial

import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.suggesting.DecisionModel
import io.github.filipbe.besave.banks.suggesting.Question
import io.github.filipbe.besave.banks.suggesting.answer
import io.github.filipbe.besave.banks.suggesting.categoryOf
import io.github.filipbe.besave.banks.suggesting.isByCard
import io.github.filipbe.besave.banks.suggesting.isSpentOrIncome
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.isActive
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.merchants.Merchant
import io.github.filipbe.besave.merchants.alwaysAsks
import io.github.filipbe.besave.merchants.merchantNamed
import io.github.filipbe.besave.merchants.merchantOf
import io.github.filipbe.besave.merchants.nameId
import io.github.filipbe.besave.orders.Item
import io.github.filipbe.besave.orders.nameOf
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.newestFirst
import io.github.filipbe.besave.transactions.splitting.isDivided
import kotlin.time.Duration
import kotlin.time.measureTimedValue

/** What the model is asked about. */
enum class Topic { Kind, ExpenseCategory, BoughtCategory, IncomeCategory }

/** Something that the Users have decided, and that the model has to find out. */
class Case<T>(val topic: Topic, private val what: String, private val question: Question<T>, private val right: T) {
    suspend fun askTo(model: DecisionModel): Result {
        val (answer, time) = measureTimedValue { model.answer(question) }
        val (best, probability) = answer.first()
        return Result(topic, what, best == right, right in answer.take(3).map { it.first }, probability, time, right, best)
    }
}

class Result(
    val topic: Topic,
    val what: String,
    val isRight: Boolean,
    val isInTop3: Boolean,
    val probability: Double,
    val time: Duration,
    /** A [Category], or whether it is an Expense or an Income. */
    val right: Any?,
    val answer: Any?,
)

/** One case for each Merchant, Payer and Own Transfer that the banks reported. */
fun Ledger.findCases(): List<Case<*>> {
    val decided = (expenses.values + incomes.values + ownTransfers.values + refunds.values).newestFirst()
        .mapNotNull { transaction -> bankTransactions[transaction.id]?.let { it.copy(name = nameOf(it)) to transaction } }
    return kindsOf(decided) + expenseCategories(decided) + incomeCategories(decided)
}

/** Refunds are found by rules, and so is money between two Bank Accounts. */
private fun Ledger.kindsOf(decided: List<Pair<BankTransaction, Transaction>>): List<Case<*>> {
    val ownNumbers = bankAccounts.values.mapNotNull { it.number }.toSet()
    return decided.filter { (payment, transaction) -> transaction !is Refund && payment.otherAccount !in ownNumbers }
        .distinctBy { (payment) -> payment.direction to aboutWhom(payment) }
        .map { (payment, transaction) -> Case(Topic.Kind, labelOf(payment), isSpentOrIncome(payment), transaction !is OwnTransfer) }
}

/** What was bought says more than a name, so each Merchant is asked about by that if it is known. */
private fun Ledger.expenseCategories(decided: List<Pair<BankTransaction, Transaction>>): List<Case<*>> = decided
    .flatMap { (payment, expense) -> if (expense is Expense) paidIn(payment, expense) else emptyList() }
    .sortedByDescending { it.items.isNotEmpty() }
    .distinctBy { it.merchant.id }
    .map { (payment, merchant, category, items) ->
        if (items.isEmpty()) {
            Case(Topic.ExpenseCategory, labelOf(payment), categoryOf(payment, except = merchant), category)
        } else {
            Case(Topic.BoughtCategory, "${labelOf(payment)} (${items.joinToString { it.name }})", categoryOf(items, except = merchant), category)
        }
    }

private data class Paid(val payment: BankTransaction, val merchant: Merchant, val category: Category, val items: List<Item>)

/** Each seller of an Order is a Merchant of its own. */
private fun Ledger.paidIn(payment: BankTransaction, expense: Expense): List<Paid> {
    val sellers = orders[payment.id]?.sellers.orEmpty()
    val merchants = when {
        sellers.isNotEmpty() -> sellers.map { seller -> Triple(seller.name, merchantNamed(seller.name), seller.items.filter { it.amountPLN != null }) }
        expense.isDivided || alwaysAsks(payment.name) -> emptyList()
        else -> listOf(Triple(payment.name, merchantOf(expense), emptyList()))
    }
    return merchants.mapNotNull { (name, merchant, items) ->
        merchant?.categoryId?.takeIf(::isActive)?.let { Paid(payment.copy(name = name), merchant, categories.getValue(it), items) }
    }
}

private fun Ledger.incomeCategories(decided: List<Pair<BankTransaction, Transaction>>): List<Case<*>> = decided
    .mapNotNull { (payment, income) -> (income as? Income)?.takeIf { isActive(it.categoryId) }?.let { payment to categories.getValue(it.categoryId) } }
    .distinctBy { (payment) -> aboutWhom(payment) }
    .map { (payment, category) -> Case(Topic.IncomeCategory, labelOf(payment), categoryOf(payment), category) }

/** Without a name, payments with the same text are the same, whatever their numbers. */
private fun aboutWhom(payment: BankTransaction) = nameId(payment.name.ifBlank { payment.description.filterNot(Char::isDigit) })

private fun labelOf(payment: BankTransaction) = payment.name.ifBlank { payment.description.lines().first() }

/** How well the model did in one topic. */
class Score(private val results: List<Result>) {
    val count get() = results.size
    val right get() = results.count { it.isRight }
    val inTop3 get() = results.count { it.isInTop3 }

    /** How many answers were at least this likely, and how many of those were wrong. */
    fun from(probability: Double): Pair<Int, Int> = results.filter { it.probability >= probability }.let { sure -> sure.size to sure.count { !it.isRight } }

    /** The lowest probability from which on at most [share] of the answers were wrong, or null if there is none. */
    fun lowestWithWrong(share: Double): Double? = results.map { it.probability }.sorted()
        .find { probability -> from(probability).let { (count, wrong) -> wrong <= count * share } }
}

/** Of the payments at each bank without an account of the other side, which are mostly by card: how many there are, and how many have a kind of shop. */
fun Ledger.kindsByBank(): Map<String, Pair<Int, Int>> = bankTransactions.values.filter { it.isByCard }
    .groupBy { bankAccounts[it.bankAccountId]?.bank.orEmpty() }
    .mapValues { (_, payments) -> payments.size to payments.count { it.merchantCategoryCode != null } }
