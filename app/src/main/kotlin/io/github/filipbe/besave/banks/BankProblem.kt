package io.github.filipbe.besave.banks

import io.github.filipbe.besave.banks.importing.ImportFailure
import java.io.IOException

/** What the User has to know when a bank did not do what they asked. */
sealed interface BankProblem {
    /** There is no [reason] if the User gave up on the bank's page. */
    data class NotConnected(val bank: String, val reason: IOException? = null) : BankProblem

    /** If the refusal is not final, a new login may help. */
    data class NamesRefused(val bank: String, val isFinal: Boolean) : BankProblem

    data class NamesNotFound(val bank: String, val reason: IOException) : BankProblem

    data class NotImported(val failures: List<ImportFailure>) : BankProblem
}
