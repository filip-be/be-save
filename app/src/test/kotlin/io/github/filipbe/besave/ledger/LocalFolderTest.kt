package io.github.filipbe.besave.ledger

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalFolderTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `writes only what has not changed, like Azure`() = runTest {
        val files = LocalFolder(folder.root)

        val first = files.write("a.json", "1", replaces = null)
        assertNull(files.write("a.json", "2", replaces = null))
        val second = files.write("a.json", "2", replaces = first)
        assertNull(files.write("a.json", "3", replaces = first))

        assertEquals(RemoteFile("2", second!!), files.read("a.json"))
        assertEquals(mapOf("a.json" to second), files.list())
    }
}
