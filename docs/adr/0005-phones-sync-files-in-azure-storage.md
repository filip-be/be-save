# Phones sync files in Azure Storage, without a server

Both Members must be able to add Transactions offline, and BeSave has to cost and need close to nothing. Each phone keeps the whole Ledger as JSON files and merges them with the same files in Azure Blob Storage, one Transaction or Category at a time, where the latest edit wins. Azure RBAC decides who may open the files, so there is no server of our own to run or patch.

## Considered Options

- **Firebase (Firestore)**: syncs offline changes without any code of ours, but adds a second cloud next to Azure, and access depends on a rules file instead of RBAC.
- **Our own API on Azure Functions**: the most code to maintain. It becomes worth it when banks are connected, because bank secrets cannot live on a phone.
- **A database on the phone and in the cloud**: two people produce so little data that the whole Ledger fits in memory.

## Consequences

- Transactions are filed by the month they were added, not by their date. A Transaction therefore never moves between files, and changing its date cannot duplicate it.
- Deleted Transactions stay in the files, marked as deleted, so that the other phone learns about the deletion.
- Writes are conditional on the file's ETag. When the other phone wrote first, the app merges again and retries.
- Every file carries a format version. An app that meets a newer version stops syncing, because writing would drop fields it does not know.
- "Latest" relies on the phones' clocks, which Android keeps accurate enough for two people.
- Nothing checks the data on the way in, so either Member's app could damage the Ledger. Azure keeps old versions of every file for a year, and Members cannot delete those. Before an old version is restored, both phones must sign out, or they merge the damage back in.
- The storage service sits behind one small interface that lists, reads and writes files, a deliberate exception to [ADR 0002](0002-simple-code-over-early-abstraction.md) so that the Ledger can move elsewhere.
