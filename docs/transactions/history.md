# History

Everyone can change everything in the Ledger, so Users want to see who changed a Transaction and what it said before.

## How it works

The app keeps every saved version of a Transaction. Opening a Transaction shows its History: who added it, who changed or deleted it, when, and what changed. The History of an [imported](../banks/importing.md) one begins with what the bank reported, and also shows what BeSave recognised by itself and when the bank told a missing name.

<img src="history.png" width="260" alt="An Expense that Ben added and Anna changed, with the old and new amount and note">

## Rules

- Versions are never changed or removed. An edit that lost to a later one is still in the History.
- The kind of shop that a bank reports is not shown, so it is not in the History either when it [came later](../banks/importing.md).
- A change is always shown against the version its User was looking at, also when several Users edited it offline.

## Out of scope

- One list of all changes in the Ledger.
- Finding deleted Transactions, or going back to an earlier version.

## References

- [Scenarios](history.feature)
- Code: [transactions/history](../../app/src/main/kotlin/io/github/filipbe/besave/transactions/history)
