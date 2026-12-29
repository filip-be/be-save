package io.github.filipbe.besave.banks.suggesting

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.replace
import java.io.File
import java.io.IOException
import kotlinx.serialization.json.Json

/** Asks the model about what waits, and keeps its [answers] in a file on this phone. They never become part of the Ledger. */
class Suggesting(folder: File, private val phone: PhoneLedger, private val modelFile: ModelFile, private val model: DecisionModel) {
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
        change(answers.only(questions().toList()))
        if (nextQuestions() == null) return
        try {
            while (true) {
                val questions = nextQuestions() ?: break // What waits can have changed in the meantime.
                answers.withNext(questions, model)?.let(::change)
            }
        } catch (_: IOException) {
            // The model does not work here. The Users decide without it.
        } finally {
            model.close()
        }
    }

    private fun nextQuestions() = if (modelFile.state == ModelState.Ready) questions().find { !it.areIn(answers) } else null

    private fun questions(): Sequence<Questions> = phone.ledger.run { findWaiting().asSequence().map(::questionsFor) }

    private fun change(changed: Answers) {
        if (changed == answers) return
        replace(file, Json.encodeToString(changed))
        answers = changed
    }
}
