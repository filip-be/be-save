# Manual entry

Users record an Expense right after paying, often in a hurry, so an amount and a Category are enough.

## How it works

An Expense has an amount, a date, a Category, and optionally a Merchant and a note. Its date starts as today. The app records who added it.

The form shows only the picked Category. Tapping it opens the full list by Category Group.

While the User types a Merchant, the form suggests those already in the Ledger, so that the same one is not saved under several names. A new name can still be typed.

Transactions are listed by date, newest first. Any User can edit or delete any of them. When an edit moves an Expense to another Category, BeSave offers to [change others](../banks/reviewing.md) at the same Merchant too.

<img src="manual-entry.png" width="260" alt="The form with an amount and a picked Category">
<img src="manual-entry-category.png" width="260" alt="The list of Categories, opened over the form">
<img src="manual-entry-list.png" width="260" alt="All Transactions, newest first">

## Rules

- All amounts are in PLN, above zero, with at most two decimals.
- The date is today or earlier.
- An Expense keeps its Retired Category when it is edited, unless the User picks another one.
- Up to five Merchants are suggested, the most used first. Names that differ only in upper and lower case count as one Merchant, suggested in its most used spelling.
- Deleting an Expense removes its Refunds with it. The app says so before the User confirms.
- A deleted Transaction cannot be restored in the app.

## Out of scope

- Savings, and amounts in other currencies.
- Repeating Transactions.
- Managing Merchants, such as renaming one or joining several ([#10](https://github.com/filip-be/be-save/issues/10)).

## References

- [Scenarios](manual-entry.feature)
- Code: [transactions/manualentry](../../app/src/main/kotlin/io/github/filipbe/besave/transactions/manualentry)
