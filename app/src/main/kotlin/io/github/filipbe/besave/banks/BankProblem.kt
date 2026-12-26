package io.github.filipbe.besave.banks

import io.github.filipbe.besave.banks.importing.ImportFailure

/** What the User has to know when a bank did not do what they asked. */
sealed interface BankProblem {
    /** There is no [reason] if the User gave up on the bank's page. */
    data class NotConnected(val bank: String, val reason: String? = null) : BankProblem

    data class NotImported(val failures: List<ImportFailure>) : BankProblem
}
