package io.github.filipbe.besave.banks.suggesting.trial

import io.github.filipbe.besave.FakeModel
import io.github.filipbe.besave.NOON
import io.github.filipbe.besave.bankTransaction
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.suggesting.DecisionModel
import io.github.filipbe.besave.banks.suggesting.LlamaModel
import io.github.filipbe.besave.expense
import io.github.filipbe.besave.ledgerOf
import java.io.File
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ModelTrialTest {
    private val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()

    @Before
    fun useOwnThread() = Dispatchers.setMain(main)

    @After
    fun stop() {
        Dispatchers.resetMain()
        main.close()
    }

    /** Never answers the first question, and closes like the real model. */
    private class SlowModel : DecisionModel {
        val asked = CompletableDeferred<Unit>()
        val fake = FakeModel()

        override suspend fun probabilities(state: String, question: String, options: List<String>): List<Double> {
            val answer = fake.probabilities(state, question, options)
            if (asked.complete(Unit)) awaitCancellation()
            return answer
        }

        override suspend fun close() {
            fake.close()
            LlamaModel(File("none")).close()
        }
    }

    @Test
    fun `can start again after it was stopped`() = runBlocking {
        val payment = bankTransaction("20.00", "Orlen")
        val ledger = ledgerOf(payment).let { it + it.decide(payment, expense("20.00", categoryId = "paliwo"), NOON) }
        val model = SlowModel()
        val trial = ModelTrial(model)
        suspend fun waitUntilOver() = withTimeout(10.seconds) { while (trial.running) delay(10) }

        withContext(main) { trial.run(ledger) }
        model.asked.await()
        withContext(main) { trial.stop() }
        waitUntilOver()
        assertFalse(model.fake.isLoaded)
        assertEquals(0, trial.results.size)

        withContext(main) { trial.run(ledger) }
        waitUntilOver()
        assertEquals(2, trial.results.size)
        assertFalse(model.fake.isLoaded)
    }
}
