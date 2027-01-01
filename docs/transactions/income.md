# Income

Users want to see what they earn next to what they spend.

## How it works

An Income has an amount, a date, a Category from the Income Group, and optionally a Payer and a note. A User adds one with the same button as an [Expense](manual-entry.md), by switching the form to Income, and any User can edit or delete it. While the User types a Payer, the form suggests up to five that are already in the Ledger, the most used first. Names that differ only in upper and lower case count as one. It is listed among the Transactions with a plus.

The [Overview](../overview/period-overview.md) shows it next to the spending.

<img src="income.png" width="260" alt="The form switched to Income, with an amount and a picked Category">

## Rules

- The rules for amounts and dates are the same as for Expenses.
- Money that came back from a purchase is a [Refund](refunds.md), not an Income.

## References

- [Scenarios](income.feature)
- Code: [transactions/income](../../app/src/main/kotlin/io/github/filipbe/besave/transactions/income)
