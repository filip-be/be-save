package io.github.filipbe.besave.ledger

import java.io.IOException
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class AzureFilesTest {
    private val azure = MockWebServer()
    private lateinit var files: AzureFiles

    @Before
    fun start() {
        azure.start()
        files = AzureFiles(azure.url("/ledger")) { "my-token" }
    }

    @After
    fun stop() = azure.close()

    @Test
    fun `lists files with their ETags`() = runTest {
        // The byte order mark at the start is what Azure really sends.
        answer(
            200,
            "\uFEFF" + """
                <?xml version="1.0" encoding="utf-8"?>
                <EnumerationResults ContainerName="ledger"><Blobs>
                  <Blob><Name>a.json</Name><Properties><Etag>0x1</Etag></Properties></Blob>
                  <Blob><Name>b.json</Name><Properties><Etag>0x2</Etag></Properties></Blob>
                </Blobs><NextMarker /></EnumerationResults>
            """.trimIndent(),
        )

        assertEquals(mapOf("a.json" to "0x1", "b.json" to "0x2"), files.list())

        val request = azure.takeRequest()
        assertEquals("GET /ledger?restype=container&comp=list HTTP/1.1", request.requestLine)
        assertEquals("Bearer my-token", request.headers["Authorization"])
    }

    @Test
    fun `reads a file`() = runTest {
        azure.enqueue(MockResponse.Builder().code(200).addHeader("ETag", "\"0x1\"").body("zażółć").build())

        assertEquals(RemoteFile("zażółć", "0x1"), files.read("a.json"))
        assertEquals("GET /ledger/a.json HTTP/1.1", azure.takeRequest().requestLine)
    }

    @Test
    fun `creates a file only if it does not exist`() = runTest {
        answer(201, "ETag" to "\"0x1\"")

        assertEquals("0x1", files.write("a.json", "{}", replaces = null))

        val request = azure.takeRequest()
        assertEquals("PUT /ledger/a.json HTTP/1.1", request.requestLine)
        assertEquals("BlockBlob", request.headers["x-ms-blob-type"])
        assertEquals("*", request.headers["If-None-Match"])
        assertEquals("{}", request.body?.utf8())
    }

    @Test
    fun `replaces a file only if it has not changed`() = runTest {
        answer(201, "ETag" to "\"0x2\"")

        assertEquals("0x2", files.write("a.json", "{}", replaces = "0x1"))
        assertEquals("\"0x1\"", azure.takeRequest().headers["If-Match"])
    }

    @Test
    fun `does not write when another phone wrote first`() = runTest {
        answer(412, "x-ms-error-code" to "ConditionNotMet")
        assertNull(files.write("a.json", "{}", replaces = "0x1"))

        answer(409, "x-ms-error-code" to "BlobAlreadyExists")
        assertNull(files.write("a.json", "{}", replaces = null))
    }

    @Test
    fun `tells a refusal from other failures`() {
        answer(403, "x-ms-error-code" to "AuthorizationPermissionMismatch")
        assertThrows(AccessRefusedException::class.java) { runTest { files.list() } }

        answer(503, "x-ms-error-code" to "ServerBusy")
        val failure = assertThrows(IOException::class.java) { runTest { files.read("a.json") } }
        assertEquals("Remote files answered 503 ServerBusy", failure.message)
    }

    @Test
    fun `tells a missing connection from an answer`() {
        azure.close()
        assertThrows(NoConnectionException::class.java) { runTest { files.list() } }
    }

    private fun answer(code: Int, body: String) = azure.enqueue(MockResponse(code, body = body))

    private fun answer(code: Int, header: Pair<String, String>) =
        azure.enqueue(MockResponse.Builder().code(code).addHeader(header.first, header.second).build())
}
