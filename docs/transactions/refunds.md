# Refunds

Users return things and get money back, sometimes only part of it and sometimes much later. They want to see what a purchase really cost.

## How it works

A User opens an Expense and adds a Refund with an amount and a date, which starts as today. The Expense shows how much of it came back. The Refund is also listed under its own date.

The Overview can count a Refund with its purchase or when the money came back, see [Period overview](../overview/period-overview.md).

<img src="refunds.png" width="260" alt="An Expense of which a part came back, with its Refund">

## Rules

- Every Refund belongs to one Expense and follows its Category. If the Expense is [divided](splitting.md), the User picks one of its Parts or the whole. For a purchase that is not in the Ledger, the User adds the Expense first.
- An Expense can have several Refunds, but together they never exceed it. Its amount cannot be lowered below them.
- A Refund is dated between its Expense and today, so an Expense cannot be moved to a date after its Refunds.
- If Users exceed the amount by adding Refunds to the same Expense offline, all of them stay, and the Expense shows that too much was refunded.
- Refunds are shown and counted only while their Expense is in the Ledger. If a later edit by another User brings a deleted Expense back, its Refunds return with it.

## References

- [Scenarios](refunds.feature)
- Code: [transactions/refunds](../../app/src/main/kotlin/io/github/filipbe/besave/transactions/refunds)
