package io.github.filipbe.besave.banks.suggesting.trial

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.filipbe.besave.R
import io.github.filipbe.besave.banks.suggesting.DecisionModel
import io.github.filipbe.besave.banks.suggesting.ModelDownload
import io.github.filipbe.besave.banks.suggesting.ModelFile
import io.github.filipbe.besave.banks.suggesting.ModelState
import io.github.filipbe.besave.categories.Category
import io.github.filipbe.besave.categories.TextWriter
import io.github.filipbe.besave.ledger.Ledger
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.DurationUnit

/** What a Suggestion would need to be a sure one, until the trial says better. */
private const val SURE = 0.9
private const val MOST_WRONG = 0.05

/** Shows how well the model works on this phone with what the Users have decided. */
@Composable
fun ModelTrialSection(file: ModelFile, onDownload: (mayCost: Boolean) -> Unit, model: DecisionModel, writer: TextWriter, ledger: Ledger) {
    val trial = viewModel { ModelTrial(model) }

    Text(stringResource(R.string.model_trial), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelLarge)
    Text(stringResource(R.string.model_trial_why))
    ModelDownload(file, onDownload)
    if (trial.running) {
        LinearProgressIndicator({ if (trial.total == 0) 0f else trial.results.size.toFloat() / trial.total }, Modifier.keepScreenOn())
        Button(trial::stop) { Text(stringResource(R.string.model_trial_stop)) }
    } else {
        Button({ trial.run(ledger) }, enabled = file.state == ModelState.Ready) { Text(stringResource(R.string.model_trial_run)) }
    }
    trial.problem?.let { Text(stringResource(R.string.model_trial_stopped, it.message.orEmpty()), color = MaterialTheme.colorScheme.error) }
    if (trial.results.isNotEmpty()) Results(trial)

    val byBank = remember(ledger) { ledger.kindsByBank() }
    if (byBank.isNotEmpty()) Heading(stringResource(R.string.model_trial_kinds))
    for ((bank, counts) in byBank) Text(stringResource(R.string.model_trial_kinds_of, bank, counts.second, counts.first))
    DraftTrial(writer)
}

@Composable
private fun Results(trial: ModelTrial) {
    val results = trial.results
    Text(stringResource(R.string.model_trial_asked, results.size, trial.total))
    // The first one also loads the model.
    val times = results.drop(1).map { it.time }.ifEmpty { listOf(results.first().time) }
    Text(stringResource(R.string.model_trial_time, seconds(times.sorted()[times.size / 2]), seconds(times.max()), seconds(results.first().time)))
    Text(stringResource(R.string.model_trial_memory, trial.memory / 1000))

    for ((topic, about) in results.groupBy { it.topic }.toSortedMap()) {
        val score = Score(about)
        Heading(stringResource(titleOf(topic)))
        Text(stringResource(R.string.model_trial_right, score.right, score.count, score.inTop3))
        val (sure, wrong) = score.from(SURE)
        Text(stringResource(R.string.model_trial_sure, percent(SURE), sure, wrong))
        val lowest = score.lowestWithWrong(MOST_WRONG)
        Text(
            if (lowest == null) stringResource(R.string.model_trial_never_sure)
            else stringResource(R.string.model_trial_lowest, "%.2f".format(lowest), score.from(lowest).first)
        )
        for (result in about.filterNot { it.isRight }.sortedByDescending { it.probability }) {
            Text(
                stringResource(R.string.model_trial_wrong, result.what, labelOf(result.right), labelOf(result.answer), percent(result.probability)),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun Heading(text: String) = Text(text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)

private fun titleOf(topic: Topic) = when (topic) {
    Topic.Kind -> R.string.model_trial_kind
    Topic.ExpenseCategory -> R.string.model_trial_expenses
    Topic.BoughtCategory -> R.string.model_trial_bought
    Topic.IncomeCategory -> R.string.model_trial_incomes
}

@Composable
private fun labelOf(answer: Any?): String = when (answer) {
    is Category -> answer.name
    false -> stringResource(R.string.own_transfer)
    else -> stringResource(R.string.model_trial_not_moved)
}

private fun percent(probability: Double) = "${(probability * 100).roundToInt()}%"

fun seconds(time: Duration) = "%.1f".format(time.toDouble(DurationUnit.SECONDS))
