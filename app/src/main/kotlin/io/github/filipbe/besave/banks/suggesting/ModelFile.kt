package io.github.filipbe.besave.banks.suggesting

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

private const val PIECE = 1 shl 20

/** Where phones get a model from. */
data class ModelSource(val url: HttpUrl, val size: Long, val sha256: String)

/** It has a GitHub release of its own, see docs/infra/onboarding.md. */
val BASAL_MINI = ModelSource(
    url = "https://github.com/filip-be/be-save/releases/download/model-basal-2.0-mini/basal-2.0-mini-Q5_K_M.gguf".toHttpUrl(),
    size = 1_168_136_320,
    sha256 = "9865d535e7497f5195a17292808d50969757ab390a5e8fbda5e9c17a3361f0b5",
)

sealed interface ModelState {
    /** So many bytes of it are here. The [problem] is why the last download stopped, or null if there was none. */
    data class Missing(val loaded: Long, val problem: IOException? = null) : ModelState
    data class Loading(val loaded: Long) : ModelState

    /** All of it has arrived, and BeSave finds out whether it is the right file. */
    data object Checking : ModelState
    data object Ready : ModelState
}

class NoWifiException : IOException("There is no Wi-Fi")

class NoSpaceException : IOException("There is not enough space on the phone")

/** What arrived is something else, and was deleted. */
class WrongFileException : IOException("The file is not the right one")

/**
 * The model's file on this phone. It is too large for the app itself, so it is downloaded once. Without free Wi-Fi, the User has to agree first.
 * There is no [file] before all of it has arrived and was checked.
 */
class ModelFile(
    private val folder: File,
    private val source: ModelSource,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Sends the requests. Null without free Wi-Fi, unless it `mayCost`. */
    private val client: (mayCost: Boolean) -> OkHttpClient?,
) {
    val file = File(folder, "model.gguf")
    private val part = File(folder, "model.gguf.part")

    var state by mutableStateOf<ModelState>(ModelState.Missing(loaded = 0))
        private set

    val size get() = source.size

    /** Looks at what is here. Call it once, before anything else. */
    fun open() {
        state = if (file.exists()) ModelState.Ready else ModelState.Missing(part.length())
    }

    /** Goes on where the last download stopped. It [mayCost] only if the User has agreed to that. */
    suspend fun download(mayCost: Boolean = false) {
        if (state !is ModelState.Missing) return
        state = ModelState.Loading(part.length())
        var problem: IOException? = null
        try {
            runInterruptible(io) {
                loadRest(mayCost)
                state = ModelState.Checking
                check()
            }
        } catch (e: IOException) {
            problem = e
        } finally { // Also if someone stopped it.
            state = if (file.exists()) ModelState.Ready else ModelState.Missing(part.length(), problem)
        }
    }

    fun delete() {
        file.delete()
        part.delete()
        open()
    }

    @SuppressLint("UsableSpace") // Android may free some more, but this is only to say so before a long download.
    private fun loadRest(mayCost: Boolean) {
        if (part.length() >= source.size) return
        val http = client(mayCost) ?: throw NoWifiException()
        folder.mkdirs()
        if (folder.usableSpace < source.size - part.length()) throw NoSpaceException()

        val request = Request.Builder().url(source.url).header("Accept-Encoding", "identity")
        if (part.length() > 0) request.header("Range", "bytes=${part.length()}-")
        http.newCall(request.build()).execute().use { response ->
            if (response.code == 416) part.delete() // There is no such rest, so it was another file.
            if (!response.isSuccessful) throw IOException("GitHub answered ${response.code}")
            // A server may also ignore what it was asked for, and start over.
            val goesOn = response.header("Content-Range").orEmpty().startsWith("bytes ${part.length()}-")
            append(response.body.byteStream(), goesOn)
        }
        if (part.length() < source.size) throw IOException("The connection ended too early")
    }

    private fun append(rest: InputStream, goesOn: Boolean) = FileOutputStream(part, goesOn).use { to ->
        val piece = ByteArray(PIECE)
        var loaded = if (goesOn) part.length() else 0
        while (loaded <= source.size) { // Not without end, if it is something else.
            val count = rest.readNBytes(piece, 0, PIECE)
            if (count == 0) break
            to.write(piece, 0, count)
            loaded += count
            state = ModelState.Loading(loaded)
        }
        to.fd.sync()
    }

    private fun check() {
        val digest = MessageDigest.getInstance("SHA-256")
        part.inputStream().use { from ->
            val piece = ByteArray(PIECE)
            while (true) {
                val count = from.read(piece)
                if (count < 0) break
                digest.update(piece, 0, count)
            }
        }
        if (digest.digest().toHexString() != source.sha256) {
            part.delete()
            throw WrongFileException()
        }
        Files.move(part.toPath(), file.toPath(), ATOMIC_MOVE)
    }
}

/** Null without Wi-Fi, or if it costs by the amount of data, such as the hotspot of another phone. Nothing goes another way, also if the Wi-Fi ends. */
fun clientOverWifi(context: Context): OkHttpClient? {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    val network = connectivity.activeNetwork ?: return null
    val capabilities = connectivity.getNetworkCapabilities(network) ?: return null
    val isFree = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    if (!isFree) return null
    return OkHttpClient.Builder()
        .socketFactory(network.socketFactory)
        .dns { host -> network.getAllByName(host).toList() }
        .build()
}
