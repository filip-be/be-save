package io.github.filipbe.besave.banks.suggesting.trial

import android.os.Debug
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.filipbe.besave.banks.suggesting.DecisionModel
import io.github.filipbe.besave.ledger.Ledger
import java.io.IOException
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Asks the model about what the Users have already decided. It keeps the answers only in memory. */
class ModelTrial(private val model: DecisionModel) : ViewModel() {
    var results by mutableStateOf(emptyList<Result>())
        private set

    var total by mutableIntStateOf(0)
        private set

    /** The most memory that the app took, in kilobytes, together with the parts of the model's file that were in memory. */
    var memory by mutableLongStateOf(0L)
        private set

    var problem by mutableStateOf<IOException?>(null)
        private set

    private var job by mutableStateOf<Job?>(null)
    val running get() = job != null

    fun run(ledger: Ledger) {
        if (running) return
        job = viewModelScope.launch {
            results = emptyList()
            memory = 0
            problem = null
            val watch = launch(Dispatchers.Default) {
                while (true) {
                    memory = maxOf(memory, Debug.getPss())
                    delay(500.milliseconds)
                }
            }
            try {
                // In a random order, so that it says something even if the User stops it early.
                val cases = withContext(Dispatchers.Default) { ledger.findCases().shuffled(Random(1)) }
                total = cases.size
                for (case in cases) try {
                    results += case.askTo(model)
                } catch (_: IllegalArgumentException) {
                    total-- // It is too long for the model, or there are too many Categories.
                }
            } catch (e: IOException) {
                problem = e
            } finally {
                watch.cancel()
                model.close()
                job = null
            }
        }
    }

    fun stop() {
        job?.cancel()
    }
}
