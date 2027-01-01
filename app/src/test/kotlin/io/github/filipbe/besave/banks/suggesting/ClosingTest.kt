package io.github.filipbe.besave.banks.suggesting

import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** The real [LlamaModel], but without a file, because closing changes threads in any case. */
class ClosingTest {
    @Test
    fun `lets a cancelled caller go on cleaning up`() = runBlocking {
        val main = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        // Many times, because it only goes wrong if the other thread takes longer than this one.
        val cleanedUp = (1..200).count {
            val started = CompletableDeferred<Unit>()
            var isCleanedUp = false
            val job = launch(main) {
                try {
                    started.complete(Unit)
                    awaitCancellation()
                } finally {
                    LlamaModel(File("none")).close()
                    isCleanedUp = true
                }
            }
            started.await()
            job.cancelAndJoin()
            isCleanedUp
        }
        main.close()

        assertEquals(200, cleanedUp)
    }
}
