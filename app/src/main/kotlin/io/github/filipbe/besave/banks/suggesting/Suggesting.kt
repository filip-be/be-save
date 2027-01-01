package io.github.filipbe.besave.banks.suggesting

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.replace
import io.github.filipbe.besave.settings.triallog.TrialLog
import io.github.filipbe.besave.settings.triallog.Work
import java.io.File
import java.io.IOException
import kotlinx.serialization.json.Json

/** Asks the model about what waits, and keeps its [answers] in a file on this phone. They never become part of the Ledger. */
class Suggesting(
    folder: File,
    private val phone: PhoneLedger,
    private val modelFile: ModelFile,
    private val model: DecisionModel,
    private val products: ShopProducts,
) {
    private val file = File(folder, "suggestions.json")

    var answers by mutableStateOf(Answers())
        private set

    /** Reads the file. Call it once, before anything else. */
    fun open() {
        answers = try {
            if (file.exists()) Json.decodeFromString(file.readText()) else Answers()
        } catch (_: IOException) {
            Answers()
        } catch (_: IllegalArgumentException) {
            Answers() // The model can say it again.
        }
    }

    fun clear() {
        file.delete()
        answers = Answers()
    }

    /** Asks until nothing is left to ask, what decides the most first. Each answer is kept at once, so a stopped run goes on later. */
    suspend fun run() {
        products.begin()
        change(answers.only(phone.ledger.run { findWaiting(products.items()).map(::questionsFor) }))
        var step = nextStep() ?: return
        val started = TrialLog.begin(Work.Suggest)
        try {
            while (true) {
                step()
                step = nextStep() ?: break // What waits can have changed in the meantime.
            }
        } catch (_: IOException) {
            // The model does not work here. The Users decide without it.
        } finally {
            model.close()
            started.end()
        }
    }

    /** Finds out what was bought before it asks what that means. Null if nothing is left to do. */
    private fun nextStep(): (suspend () -> Unit)? {
        if (modelFile.state != ModelState.Ready) return null
        val ledger = phone.ledger
        val emails = products.clearEmails()
        for (waiting in ledger.findWaiting(products.items())) {
            products.unreadIn(waiting.bankTransactions, emails)?.let { return { products.lookInto(it) } }
            val questions = ledger.questionsFor(waiting)
            if (!questions.areIn(answers)) return { answers.withNext(questions, model)?.let(::change) }
        }
        return null
    }

    private fun change(changed: Answers) {
        if (changed == answers) return
        replace(file, Json.encodeToString(changed))
        answers = changed
    }
}
