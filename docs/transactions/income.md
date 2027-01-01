# Income

Users want to see what they earn next to what they spend.

## How it works

An Income has an amount, a date, a Payer, a Category from the Income Group, and optionally a note. A User adds one with the same button as an [Expense](manual-entry.md), by switching the form to Income, and any User can edit or delete it. It is listed among the Transactions with a plus.

The Payer is picked as a [Merchant](manual-entry.md) is: from a list that can be searched, or added there by name. Picking one also picks the Category that the Users last gave their Income, as long as the User has picked none. So for a known Payer, an amount is enough.

The [Overview](../overview/period-overview.md) shows it next to the spending.

<img src="income.png" width="260" alt="The form switched to Income, with an amount, a picked Payer and their Category">

## Rules

- The rules for amounts and dates are the same as for Expenses.
- An Income is not saved without a Payer and a Category. One from before Payers were needed can still be seen, and asks for a Payer when it is edited. The next money with the same name at the bank gets that name as its Payer.
- The list of Payers holds everyone who an Income in the Ledger came from, the most used first. Names that differ only in upper and lower case count as one.
- Payers are not in the list of [Merchants](../merchants/managing-merchants.md), and have no settings of their own.
- Money that came back from a purchase is a [Refund](refunds.md), not an Income.

## References

- [Scenarios](income.feature)
- Code: [transactions/income](../../app/src/main/kotlin/io/github/filipbe/besave/transactions/income)
