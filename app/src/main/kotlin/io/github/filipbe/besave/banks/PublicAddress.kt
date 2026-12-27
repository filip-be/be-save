package io.github.filipbe.besave.banks

import java.io.IOException
import java.time.Duration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** An import waits no longer than this, because it also works without the address. */
private val PATIENCE = Duration.ofSeconds(5)

/** An IPv4 or IPv6 address, and not the login page of a public Wi-Fi. */
private val ADDRESS = Regex("""[0-9A-Fa-f.:]{3,45}""")

/** The phone's address on the internet, which it does not know itself. The service at [url] answers with nothing else. */
class PublicAddress(private val url: HttpUrl, private val io: CoroutineDispatcher = Dispatchers.IO) {
    private val http = OkHttpClient.Builder().callTimeout(PATIENCE).build()

    /** Null if the service does not say. */
    suspend fun find(): String? = runInterruptible(io) {
        try {
            http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                response.body.string().trim().takeIf { response.isSuccessful && ADDRESS.matches(it) }
            }
        } catch (_: IOException) {
            null
        }
    }
}
