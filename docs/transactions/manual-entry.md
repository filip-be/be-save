# Manual entry

Users record an Expense right after paying, often in a hurry, so an amount and a known Merchant are enough.

## How it works

An Expense has an amount, a Merchant, a Category, a date, and optionally a note. Instead of one Category, it can be [divided](splitting.md) into Parts. Its date starts as today. The app records who added it.

The form shows only the picked Merchant and the picked Category. Tapping one opens the full list.

The list of Merchants can be searched. If the right one is missing, the User adds it there by its name, and it is saved with the Expense. Picking a [Merchant](../merchants/managing-merchants.md) also picks its Category, as long as the User has picked none.

Categories are listed by Category Group.

Transactions are listed by date, newest first. Any User can edit or delete any of them. If an Expense gets another Category than its Merchant has, BeSave asks whether only this one is different, and offers to [change others](../banks/reviewing.md) too.

<img src="manual-entry.png" width="260" alt="The form with an amount, a picked Merchant and its Category">
<img src="manual-entry-merchant.png" width="260" alt="The list of Merchants, opened over the form">
<img src="manual-entry-category.png" width="260" alt="The list of Categories, opened over the form">
<img src="manual-entry-list.png" width="260" alt="All Transactions, newest first">

## Rules

- All amounts are in PLN, above zero, with at most two decimals.
- The date is today or earlier.
- An Expense keeps its Retired Category when it is edited, unless the User picks another one.
- An Expense is not saved without a Merchant and a Category. One from before Merchants were needed can still be seen, and asks for a Merchant when it is edited.
- The list of Merchants shows each once, the most used first. The search finds them by their names and by their names at the banks. A name that is already taken cannot be added again.
- Deleting an Expense removes its Refunds with it. The app says so before the User confirms.
- A deleted Transaction cannot be restored in the app.

## Out of scope

- Savings, and amounts in other currencies.
- Repeating Transactions.

## References

- [Scenarios](manual-entry.feature)
- Code: [transactions/manualentry](../../app/src/main/kotlin/io/github/filipbe/besave/transactions/manualentry)
