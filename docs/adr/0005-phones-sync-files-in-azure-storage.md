# Phones sync files in Azure Storage, without a server

BeSave is built for two people. They must be able to add Transactions offline, and it has to cost and need close to nothing. Each phone keeps the whole Ledger as JSON files and merges them with the same files in Azure Blob Storage, one Transaction or Category at a time. Every edit is saved as a new version next to the earlier ones, so merging means keeping the versions of both sides, and the latest version is the one that counts. Azure RBAC decides who may open the files, so there is no server of our own to run or patch.

## Considered Options

- **Firebase (Firestore)**: syncs offline changes without any code of ours, but adds a second cloud next to Azure, and access depends on a rules file instead of RBAC.
- **Our own API on Azure Functions**: the most code to maintain. It would become worth it with a bank secret shared by all Users, which cannot live on a phone. [ADR 0007](0007-each-phone-reads-its-users-banks.md) avoids such a secret.
- **A database on the phone and in the cloud**: two people produce so little data that the whole Ledger fits in memory.

## Consequences

- Each file holds all Transactions added in one month, whatever their dates. A Transaction therefore never moves between files, and changing its date cannot duplicate it. The price is that an Overview has to look through all files, because a December Expense may be added the next summer. The phone holds all of them in memory anyway, and a sync downloads only files that changed.
- No edit is ever lost, and the History of a Transaction comes for free. The files also hold every old version, which is little with few edits.
- A deletion is a version too, marked as deleted, so that other phones learn about it.
- A whole file is uploaded at once, on condition that its ETag shows nobody else has changed it since it was read. If another phone wrote first, the app downloads the file, merges it Transaction by Transaction, and uploads it again.
- Every file carries a format version. An app that meets a newer version stops syncing, because writing would drop fields it does not know.
- "Latest" relies on the phones' clocks, which Android keeps accurate enough here.
- Nothing checks the data on the way in, so any User's app could damage the Ledger. Azure keeps an old version for a year after it was written, and for at least 30 days after it was replaced. Users cannot delete those. Before an old version is restored, all phones must sign out, or they merge the damage back in.
- The storage service sits behind one small interface that lists, reads and writes files, a deliberate exception to [ADR 0002](0002-simple-code-over-early-abstraction.md) so that the Ledger can move elsewhere.
