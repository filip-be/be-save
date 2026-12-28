package io.github.filipbe.besave.transactions

import java.math.BigDecimal
import java.time.LocalDate

/** Why a Transaction cannot be saved. */
sealed interface Problem

sealed interface AmountProblem : Problem {
    data object NotANumber : AmountProblem
    data object NotAboveZero : AmountProblem
    data object TooManyDecimals : AmountProblem

    /** An Expense cannot become smaller than its Refunds. */
    data class AlreadyRefunded(val amount: BigDecimal) : AmountProblem

    /** Refunds cannot exceed their Expense. */
    data class MoreThanLeft(val left: BigDecimal) : AmountProblem
}

sealed interface DateProblem : Problem {
    data object InFuture : DateProblem

    /** An Expense cannot be moved past its first Refund. */
    data class AfterRefund(val date: LocalDate) : DateProblem

    /** Money cannot come back before it was spent. */
    data class BeforeExpense(val date: LocalDate) : DateProblem
}

data object MerchantMissing : Problem

data object PayerMissing : Problem

data object CategoryMissing : Problem

/** Something is wrong with one Part. */
data class PartProblem(val partId: String, val problem: Problem) : Problem

/** The Parts do not make up the Expense. */
sealed interface PartsProblem : Problem {
    data object OnlyOne : PartsProblem

    /** Below zero if they are more than the Expense. */
    data class NotAddingUp(val left: BigDecimal) : PartsProblem

    data class RefundedOneRemoved(val amount: BigDecimal) : PartsProblem
}
