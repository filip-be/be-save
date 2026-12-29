package io.github.filipbe.besave.banks.suggesting.trial

import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.banks.suggesting.DecisionModel
import io.github.filipbe.besave.banks.suggesting.answer
import io.github.filipbe.besave.banks.suggesting.isProduct
import io.github.filipbe.besave.banks.suggesting.linesWithPrice
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.orders.FoundEmail
import io.github.filipbe.besave.orders.describe
import io.github.filipbe.besave.orders.describeGmail
import io.github.filipbe.besave.transactions.Direction
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.measureTimedValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch

/** Enough to see how well it works. */
private const val MOST_EMAILS = 5

/** What the model found in the email of a shop. */
class ReadEmail(val merchant: String, val email: FoundEmail.OfShop, val asked: Int, val products: List<String>, val time: Duration)

/** Lets the model find the products in emails of shops. It keeps them only in memory. */
class EmailTrial(private val model: DecisionModel) : ViewModel() {
    var emails by mutableStateOf(emptyList<ReadEmail>())
        private set

    var problem by mutableStateOf<IOException?>(null)
        private set

    /** Null until it was started, and false once it is over. */
    var running by mutableStateOf<Boolean?>(null)
        private set

    fun run(ledger: Ledger, emailsAbout: (BankTransaction) -> Flow<FoundEmail>) {
        if (running == true) return
        running = true
        emails = emptyList()
        problem = null
        viewModelScope.launch {
            try {
                for (review in ledger.findReviews().joint.filter { it.direction == Direction.Out && it.merchant == null }) {
                    if (emails.size == MOST_EMAILS) break
                    // Of several, nobody knows which is the right one.
                    val email = review.bankTransactions.firstNotNullOfOrNull { emailsAbout(it).filterIsInstance<FoundEmail.OfShop>().toList().singleOrNull() } ?: continue
                    val lines = linesWithPrice(email.text)
                    val (products, time) = measureTimedValue { lines.filter { model.answer(isProduct(it)).first().first } }
                    emails += ReadEmail(review.name, email, lines.size, products, time)
                }
            } catch (e: IOException) {
                problem = e
            } finally {
                model.close()
                running = false
            }
        }
    }
}

/** Shows what the model takes for products in the emails of a few new Merchants. */
@Composable
fun EmailTrialSection(isReady: Boolean, model: DecisionModel, ledger: Ledger, emailsAbout: (BankTransaction) -> Flow<FoundEmail>) {
    val trial = viewModel { EmailTrial(model) }

    Heading(stringResource(R.string.model_trial_emails))
    Text(stringResource(R.string.model_trial_emails_why, MOST_EMAILS))
    if (trial.running == true) {
        LinearProgressIndicator(Modifier.keepScreenOn())
    } else {
        Button({ trial.run(ledger, emailsAbout) }, enabled = isReady) { Text(stringResource(R.string.model_trial_read_emails)) }
    }
    for (read in trial.emails) {
        Text(stringResource(R.string.model_trial_email, read.merchant, read.email.subject, read.asked, seconds(read.time)))
        for (product in read.products) Text("• $product")
        if (read.products.isEmpty()) Text(stringResource(R.string.model_trial_no_products))
        if (read.email.items.isNotEmpty()) Text(stringResource(R.string.model_trial_email_says, read.email.items.joinToString { it.describe() }), style = MaterialTheme.typography.bodySmall)
    }
    if (trial.running == false && trial.emails.isEmpty()) Text(stringResource(R.string.model_trial_no_emails))
    trial.problem?.let { Text(stringResource(R.string.model_trial_stopped, describeGmail(it)), color = MaterialTheme.colorScheme.error) }
}
