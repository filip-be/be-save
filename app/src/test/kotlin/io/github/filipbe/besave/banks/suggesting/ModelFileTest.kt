package io.github.filipbe.besave.banks.suggesting

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.SocketEffect
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Larger than one piece. */
private const val SIZE = 3_000_000

class ModelFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = MockWebServer().apply { start() }
    private val content = Random(1).nextBytes(SIZE)
    private val source = ModelSource(server.url("/model.gguf"), SIZE.toLong(), sha256(content))
    private val model by lazy { File(folder.root, "model") }
    private val part get() = File(model, "model.gguf.part")
    private var wifi: OkHttpClient? = OkHttpClient()
    private val mobile = OkHttpClient()

    @After
    fun stop() = server.close()

    private fun modelFile(source: ModelSource = this.source) = ModelFile(model, source, Dispatchers.IO) { mayCost -> if (mayCost) mobile else wifi }.apply { open() }

    private fun answer(bytes: ByteArray, code: Int = 200, vararg headers: Pair<String, String>) = MockResponse.Builder()
        .code(code).body(Buffer().write(bytes)).apply { headers.forEach { (name, value) -> setHeader(name, value) } }

    private fun ModelFile.downloadNow() = runBlocking { download() }

    private fun ModelFile.problem() = (state as ModelState.Missing).problem

    @Test
    fun `downloads the file once`() {
        val file = modelFile()
        assertEquals(ModelState.Missing(0), file.state)
        server.enqueue(answer(content).build())
        file.downloadNow()

        assertEquals(ModelState.Ready, file.state)
        assertArrayEquals(content, file.file.readBytes())
        assertEquals(listOf("model.gguf"), model.list()!!.asList())
        assertNull(server.takeRequest().headers["Range"])

        file.downloadNow()
        assertEquals(1, server.requestCount)
        assertEquals("Also after a restart", ModelState.Ready, modelFile().state)
    }

    @Test
    fun `goes on where a lost connection stopped, also after a restart`() {
        server.enqueue(answer(content).onResponseBody(SocketEffect.ShutdownConnection).build())
        val file = modelFile()
        file.downloadNow()
        val loaded = (file.state as ModelState.Missing).loaded
        assertTrue(file.problem() is IOException)
        assertTrue("$loaded", loaded in 1 until SIZE)
        assertFalse(file.file.exists())

        val again = modelFile()
        assertEquals(ModelState.Missing(loaded), again.state)
        val rest = content.copyOfRange(loaded.toInt(), SIZE)
        server.enqueue(answer(rest, 206, "Content-Range" to "bytes $loaded-${SIZE - 1}/$SIZE").build())
        again.downloadNow()

        server.takeRequest()
        assertEquals("bytes=$loaded-", server.takeRequest().headers["Range"])
        assertArrayEquals(content, again.file.readBytes())
    }

    @Test
    fun `starts over if the server does, or if there is no such rest`() {
        model.mkdirs()
        part.writeBytes(ByteArray(1_000))
        server.enqueue(answer(content).build())
        val file = modelFile()
        file.downloadNow()
        assertArrayEquals(content, file.file.readBytes())

        file.delete()
        assertEquals(emptyList<String>(), model.list()!!.asList())
        part.writeBytes(ByteArray(1_000))
        server.enqueue(answer(ByteArray(0), 416).build())
        file.open()
        file.downloadNow()
        assertEquals(ModelState.Missing(0).loaded, (file.state as ModelState.Missing).loaded)
        server.enqueue(answer(content).build())
        file.downloadNow()
        assertEquals(ModelState.Ready, file.state)
    }

    @Test
    fun `keeps nothing that is another file, however long`() {
        for (wrong in listOf(content.copyOf().also { it[5]++ }, content + content + content)) {
            server.enqueue(answer(wrong).build())
            val file = modelFile()
            file.downloadNow()

            assertTrue("${file.problem()}", file.problem() is WrongFileException)
            assertEquals(emptyList<String>(), model.list()!!.asList())
        }
    }

    @Test
    fun `asks nobody without Wi-Fi or without enough space`() {
        wifi = null
        val file = modelFile()
        file.downloadNow()
        assertTrue(file.problem() is NoWifiException)

        wifi = OkHttpClient()
        val tooLarge = modelFile(source.copy(size = Long.MAX_VALUE))
        tooLarge.downloadNow()
        assertTrue(tooLarge.problem() is NoSpaceException)
        assertEquals(0, server.requestCount)
    }

    // @id:banks/suggestions/downloads-without-wifi
    @Test
    fun `downloads the file without Wi-Fi if the User agrees`() {
        wifi = null
        val file = modelFile()
        file.downloadNow()
        assertTrue(file.problem() is NoWifiException)
        assertEquals(0, server.requestCount)

        server.enqueue(answer(content).build())
        runBlocking { file.download(mayCost = true) }
        assertEquals(ModelState.Ready, file.state)
    }

    @Test
    fun `says that nobody has published it`() {
        server.enqueue(answer(ByteArray(0), 404).build())
        val file = modelFile()
        file.downloadNow()

        assertEquals("GitHub answered 404", file.problem()?.message)
        assertEquals(0L, part.length())
    }

    @Test
    fun `can go on after it was stopped`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        server.enqueue(answer(content).throttleBody(200_000, 100, java.util.concurrent.TimeUnit.MILLISECONDS).build())
        val file = modelFile()
        val download = launch(Dispatchers.Default) {
            started.complete(Unit)
            file.download()
        }
        started.await()
        while ((file.state as? ModelState.Loading)?.loaded?.let { it > 0 } != true) kotlinx.coroutines.delay(10)
        download.cancelAndJoin()

        assertTrue("${file.state}", (file.state as ModelState.Missing).loaded > 0)
        server.enqueue(answer(content).build())
        file.download()
        assertEquals(ModelState.Ready, file.state)
    }
}

private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
