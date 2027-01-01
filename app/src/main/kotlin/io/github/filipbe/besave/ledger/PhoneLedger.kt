package io.github.filipbe.besave.ledger

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.filipbe.besave.banks.importing.recogniseWaiting
import io.github.filipbe.besave.categories.starterLedger
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import kotlinx.serialization.json.Json

/** A remote file as this phone last knew it. */
data class SyncedFile(val content: Ledger, val etag: String)

/**
 * The phone's own copy of the Ledger, in two folders: `ledger` holds what the User sees, and `synced` holds
 * the remote files as last known. What is only in the first one is waiting to sync, so no flags are needed.
 */
class PhoneLedger(folder: File) {
    private val ledgerFolder = File(folder, "ledger")
    private val syncedFolder = File(folder, "synced")

    var ledger by mutableStateOf(starterLedger)
        private set

    var synced by mutableStateOf(emptyMap<String, SyncedFile>())
        private set

    /** Changes that only this phone has. */
    val waiting by derivedStateOf {
        synced.values.fold(ledger - starterLedger) { waiting, file -> waiting - file.content }
    }

    /** Reads the files. Call it once, before anything else. */
    @Synchronized
    fun open() {
        ledger = ledgerFolder.ledgerFiles().fold(starterLedger) { ledger, file -> ledger + ledgerFrom(file.readText()) }
        synced = syncedFolder.ledgerFiles().associate { file ->
            file.name to Json.decodeFromString<RemoteFile>(file.readText()).toSyncedFile()
        }
    }

    /**
     * Saves new versions, whether from a User, a bank or another phone, and what BeSave can now decide of all that waits.
     * They are safely on the phone when this returns.
     */
    @Synchronized
    fun add(versions: Ledger) {
        val received = ledger + versions
        val recognised = received.recogniseWaiting()
        val merged = if (recognised.isEmpty()) received else received + ledgerWith(recognised)
        val current = ledger.files()
        for ((name, content) in merged.files()) {
            if (content != current[name]) replace(File(ledgerFolder, name), content.toJson())
        }
        ledger = merged
    }

    /** Adds what [change] makes of the Ledger as it is now, so that it cannot miss what arrives at the same time. */
    @Synchronized
    fun change(change: (Ledger) -> Ledger) = add(change(ledger))

    /** Merges remote files into the Ledger. */
    @Synchronized
    fun receive(files: Map<String, RemoteFile>) {
        add(files.values.fold(Ledger()) { all, file -> all + ledgerFrom(file.content) })
        for ((name, file) in files) markSynced(name, file)
    }

    @Synchronized
    fun markSynced(name: String, file: RemoteFile) {
        replace(File(syncedFolder, name), Json.encodeToString(file))
        synced += name to file.toSyncedFile()
    }

    /**
     * Deletes what is known about the remote files first. If the phone stops in between, it downloads everything again.
     * The other way round, it would take the missing versions for synced ones and overwrite the remote files without them.
     */
    @Synchronized
    fun clear() {
        syncedFolder.deleteRecursively()
        ledgerFolder.deleteRecursively()
        ledger = starterLedger
        synced = emptyMap()
    }
}

private fun RemoteFile.toSyncedFile() = SyncedFile(ledgerFrom(content), etag)

private fun File.ledgerFiles() = listFiles().orEmpty().filter { isLedgerFile(it.name) }

/** Leaves either the old file or the new one, also if the phone switches off in between. */
fun replace(file: File, content: String) {
    file.parentFile!!.mkdirs()
    val new = File(file.path + ".new")
    FileOutputStream(new).use {
        it.write(content.toByteArray())
        it.fd.sync()
    }
    Files.move(new.toPath(), file.toPath(), ATOMIC_MOVE)
}
