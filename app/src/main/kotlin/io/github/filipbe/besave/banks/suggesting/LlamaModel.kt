package io.github.filipbe.besave.banks.suggesting

import io.github.filipbe.besave.settings.triallog.TrialLog
import io.github.filipbe.besave.settings.triallog.Work
import java.io.File
import java.io.IOException
import kotlin.math.exp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Runs the model in a GGUF [file] on the phone with llama.cpp. The first question loads it, which takes a while and
 * more than a gigabyte of memory until [close].
 *
 * A question throws an [IOException] if the model does not work here, for example because the file is not a model, and
 * an [IllegalArgumentException] if it is too long or has too many options.
 */
class LlamaModel(private val file: File) : DecisionModel {
    /** One thing at a time, so that the model is never freed while it answers. */
    private val background = Dispatchers.Default.limitedParallelism(1)

    /** The address of the loaded model, or 0. */
    private var model = 0L

    override suspend fun probabilities(state: String, question: String, options: List<String>): List<Double> {
        require(options.size in 1..CODES.size) { "${options.size} options" }
        val parts = promptFor(state, question, options).map(String::toByteArray).toTypedArray()
        return withContext(background) {
            if (model == 0L) {
                loadLibrary()
                model = TrialLog.timed(Work.LoadModel) { load(file.path.toByteArray()) }
            }
            softmax(score(model, parts, CODES.take(options.size).map(String::toByteArray).toTypedArray()))
        }
    }

    /**
     * Another question would load the model again. [NonCancellable] is around both changes of threads, because the way back
     * from [background] would otherwise end a cancelled caller here, before the rest of its cleaning up.
     */
    override suspend fun close() = withContext(NonCancellable) {
        withContext(background) {
            if (model != 0L) free(model)
            model = 0L
        }
    }

    private fun loadLibrary() = try {
        System.loadLibrary("llamamodel")
    } catch (e: UnsatisfiedLinkError) {
        throw IOException("BeSave has no llama.cpp for this processor", e)
    }

    private external fun load(path: ByteArray): Long

    private external fun score(model: Long, parts: Array<ByteArray>, codes: Array<ByteArray>): FloatArray

    private external fun free(model: Long)
}

private fun softmax(scores: FloatArray): List<Double> {
    val highest = scores.max()
    val weights = scores.map { exp((it - highest).toDouble()) }
    return weights.map { it / weights.sum() }
}
