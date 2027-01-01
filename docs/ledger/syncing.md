# Syncing

Users add Transactions wherever they are, also without a connection, and all of them want to see the same Ledger.

## How it works

Each phone holds the whole Ledger, so everything works offline. While the app is open and has a connection, it syncs: when it is opened, after every change, when the connection returns, and when the User pulls to refresh. The app shows whether any changes are still waiting.

When several Users changed the same Transaction or Category, the latest edit wins as a whole. Deleting counts as an edit. Earlier edits stay in the [History](../transactions/history.md).

<img src="syncing.png" width="260" alt="A banner above the Transactions says that there is no connection and three changes are waiting to sync">

## Rules

- A change is saved on the phone before it syncs, and it is never lost because of a failed sync.
- Changes to different Transactions never affect each other.
- A later version of the app may save details that an older one does not know, such as receipts. The older app would drop them when it uploads, so it stops syncing and asks for an update instead. Its own changes wait on the phone.

## Out of scope

- Syncing while the app is closed.
- Choosing between versions of a Transaction by hand.

## References

- [Scenarios](syncing.feature)
- Code: [ledger](../../app/src/main/kotlin/io/github/filipbe/besave/ledger)
- [ADR 0005: Phones sync files in Azure Storage](../adr/0005-phones-sync-files-in-azure-storage.md)
