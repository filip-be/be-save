package io.github.filipbe.besave.ledger

import java.io.IOException
import java.io.InputStream
import java.time.Instant
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.w3c.dom.Element

/** Files in an Azure Blob Storage container, opened with the User's own token. */
class AzureFiles(private val container: HttpUrl, private val token: suspend () -> String) : RemoteFiles {

    private val http = OkHttpClient()

    /** Azure lists up to 5000 files at once. At one Transaction file a month, that is plenty. */
    override suspend fun list(): Map<String, String> {
        val url = container.newBuilder()
            .addQueryParameter("restype", "container")
            .addQueryParameter("comp", "list")
            .build()
        return send(request(url)) { response ->
            response.requireSuccess()
            readListing(response.body.byteStream())
        }
    }

    override suspend fun read(name: String): RemoteFile =
        send(request(fileUrl(name))) { response ->
            response.requireSuccess()
            RemoteFile(response.body.string(), response.etag())
        }

    override suspend fun write(name: String, content: String, replaces: String?): String? {
        val request = request(fileUrl(name))
            .header("x-ms-blob-type", "BlockBlob")
            .put(content.toRequestBody())
        if (replaces == null) {
            request.header("If-None-Match", "*")
        } else {
            request.header("If-Match", "\"$replaces\"")
        }

        return send(request) { response ->
            if (response.saysAnotherPhoneWroteFirst()) {
                null
            } else {
                response.requireSuccess()
                response.etag()
            }
        }
    }

    private fun fileUrl(name: String) = container.newBuilder().addPathSegment(name).build()

    private suspend fun request(url: HttpUrl) = Request.Builder().url(url).headers(
        Headers.Builder()
            .add("Authorization", "Bearer ${token()}")
            .add("x-ms-version", "2026-04-06")
            .add("x-ms-date", Instant.now())
            .build()
    )

    private suspend fun <T> send(request: Request.Builder, read: (Response) -> T): T =
        withContext(Dispatchers.IO) {
            val response = try {
                http.newCall(request.build()).execute()
            } catch (e: IOException) {
                throw NoConnectionException(e)
            }
            response.use(read)
        }
}

private fun Response.saysAnotherPhoneWroteFirst() =
    code == 412 || (code == 409 && header("x-ms-error-code") == "BlobAlreadyExists")

private fun Response.requireSuccess() {
    if (code == 403) throw AccessRefusedException()
    if (!isSuccessful) throw IOException("Remote files answered $code ${header("x-ms-error-code").orEmpty()}")
}

private fun Response.etag() = header("ETag")!!.withoutQuotes()

private fun readListing(xml: InputStream): Map<String, String> {
    val files = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml).getElementsByTagName("Blob")
    return (0 until files.length)
        .map { files.item(it) as Element }
        .associate { it.textOf("Name") to it.textOf("Etag").withoutQuotes() }
}

private fun Element.textOf(tag: String) = getElementsByTagName(tag).item(0).textContent

/** Azure puts ETags in quotes in headers but not in listings. */
private fun String.withoutQuotes() = trim('"')
