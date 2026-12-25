package io.github.filipbe.besave.access.signin

import io.github.filipbe.besave.ledger.RemoteFiles
import java.io.IOException
import java.util.UUID

private const val TEST_FILE = "access-check.txt"

/**
 * Proves that the User can write, list and read files where the Ledger is kept. Throws if they can't.
 * The test file stays there, and the next check overwrites it.
 */
suspend fun checkAccess(files: RemoteFiles) {
    val content = UUID.randomUUID().toString()
    val etag = files.write(TEST_FILE, content, replaces = files.list()[TEST_FILE])
    if (etag == null || files.list()[TEST_FILE] != etag || files.read(TEST_FILE) != content) {
        throw IOException("The test file changed during the check, perhaps by another phone")
    }
}
