package io.github.filipbe.besave.ledger

import java.io.IOException
import kotlinx.serialization.Serializable

/** The place all phones share, where the Ledger's files are kept. */
interface RemoteFiles {
    /** The names of all files, each with its ETag. An ETag changes whenever its file does. */
    suspend fun list(): Map<String, String>

    suspend fun read(name: String): RemoteFile

    /**
     * Writes a file only if its ETag is still [replaces], or if it doesn't exist yet when [replaces] is null.
     * Returns the new ETag, or null if another phone wrote first.
     */
    suspend fun write(name: String, content: String, replaces: String?): String?
}

@Serializable
data class RemoteFile(val content: String, val etag: String)

/** The phone could not reach the remote files or the sign-in. */
class NoConnectionException(cause: Throwable) : IOException(cause)

/** The signed-in account may not open the Ledger's files. */
class AccessRefusedException : IOException("Access refused")
