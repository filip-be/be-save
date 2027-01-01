package io.github.filipbe.besave.categories

import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Generation
import java.io.IOException

/** Writes short texts on the phone. */
interface TextWriter {
    /** Whether this phone can do it. */
    suspend fun isAvailable(): Boolean

    /** Throws an [IOException] if it does not work now. */
    suspend fun write(prompt: String): String
}

/** Google's own model, which only some phones have, such as the Pixel 9. */
class GeminiNano : TextWriter {
    private val model by lazy { Generation.getClient() }

    override suspend fun isAvailable() = try {
        model.checkStatus() != FeatureStatus.UNAVAILABLE
    } catch (_: GenAiException) {
        false
    }

    override suspend fun write(prompt: String): String = try {
        // Android gets the model once an app needs it.
        if (model.checkStatus() != FeatureStatus.AVAILABLE) model.download().collect { if (it is DownloadStatus.DownloadFailed) throw it.e }
        model.generateContent(prompt).candidates.firstOrNull()?.text.orEmpty().trim()
    } catch (e: GenAiException) {
        throw IOException(e.message, e)
    }
}

/** Asks a [TextWriter] what belongs in the Category called [name]. */
fun promptForWhatBelongs(name: String) = """
    Kategoria wydatków w domowym budżecie: $name
    Wypisz po przecinku od 3 do 6 rodzajów sklepów, usług lub produktów, które do niej należą.
    Pisz po polsku i małymi literami, bez zdań i bez kropki. Przykład dla kategorii Paliwo: stacje paliw, ładowanie samochodu, gaz do samochodu
""".trimIndent()
