# Manual entry

Users record an Expense right after paying, often in a hurry, so an amount and a Category are enough.

## How it works

An Expense has an amount, a date, a Category, and optionally a Shop and a note. Its date starts as today. The app records who added it.

The form shows only the picked Category. Tapping it opens the full list by Category Group.

Transactions are listed by date, newest first. Any User can edit or delete any of them.

<img src="manual-entry.png" width="260" alt="The form with an amount and a picked Category">
<img src="manual-entry-category.png" width="260" alt="The list of Categories, opened over the form">
<img src="manual-entry-list.png" width="260" alt="All Transactions, newest first">

## Rules

- All amounts are in PLN, above zero, with at most two decimals.
- The date is today or earlier.
- An Expense keeps its Retired Category when it is edited, unless the User picks another one.
- Deleting an Expense removes its Refunds with it. The app says so before the User confirms.
- A deleted Transaction cannot be restored in the app.

## Out of scope

- Income, savings and other currencies.
- Repeating Transactions.

## References

- [Scenarios](manual-entry.feature)
- Code: [transactions/manualentry](../../app/src/main/kotlin/io/github/filipbe/besave/transactions/manualentry)
