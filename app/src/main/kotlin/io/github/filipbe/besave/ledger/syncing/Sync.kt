package io.github.filipbe.besave.ledger.syncing

import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.RemoteFile
import io.github.filipbe.besave.ledger.RemoteFiles
import io.github.filipbe.besave.ledger.files
import io.github.filipbe.besave.ledger.isLedgerFile
import io.github.filipbe.besave.ledger.toJson
import java.io.IOException

private const val ATTEMPTS = 5

/** Exchanges new versions with the remote files. If it throws, nothing is lost and it can simply run again. */
suspend fun sync(phone: PhoneLedger, remote: RemoteFiles) {
    repeat(ATTEMPTS) {
        if (syncOnce(phone, remote)) return
    }
    throw IOException("Other phones kept writing at the same time")
}

/** Returns false if another phone wrote a file after this one had read it. */
private suspend fun syncOnce(phone: PhoneLedger, remote: RemoteFiles): Boolean {
    val etags = remote.list().filterKeys(::isLedgerFile)
    val changed = etags.filter { (name, etag) -> phone.synced[name]?.etag != etag }.keys
    phone.receive(changed.associateWith { remote.read(it) })

    for ((name, content) in phone.ledger.files()) {
        val theirs = phone.synced[name].takeIf { name in etags }
        if (content == theirs?.content) continue

        val json = content.toJson()
        val etag = remote.write(name, json, replaces = theirs?.etag) ?: return false
        phone.markSynced(name, RemoteFile(json, etag))
    }
    return true
}
