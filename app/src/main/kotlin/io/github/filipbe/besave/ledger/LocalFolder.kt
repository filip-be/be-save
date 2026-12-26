package io.github.filipbe.besave.ledger

import java.io.File
import java.util.UUID

/** Stands in for Azure in debug builds and tests. */
class LocalFolder(private val folder: File) : RemoteFiles {

    override suspend fun list() = folder.listFiles().orEmpty().associate { it.name to etag(it.readText()) }

    override suspend fun read(name: String): RemoteFile {
        val content = File(folder, name).readText()
        return RemoteFile(content, etag(content))
    }

    override suspend fun write(name: String, content: String, replaces: String?): String? = synchronized(this) {
        val file = File(folder, name)
        val current = if (file.exists()) etag(file.readText()) else null
        if (current != replaces) return null

        folder.mkdirs()
        file.writeText(content)
        etag(content)
    }

    private fun etag(content: String) = UUID.nameUUIDFromBytes(content.toByteArray()).toString()
}
