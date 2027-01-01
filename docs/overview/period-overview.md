# Period overview

Users want to see how much they spent in a month, a year or any stretch of days, such as a holiday, on what, and whether it was more than they earned.

## How it works

The Overview opens on the current month. The User can step to other months, switch to a year, or pick a first and last day. It shows the total, then the amount for each Category Group, largest first. A group opens into its Categories, and a Category into its Transactions.

If there was any Income in the Period, the Overview also shows its total and what is left after the spending. The Income opens into its Categories in the same way.

When the Period touches more than one calendar month, bars show the total of each month.

A switch decides when Refunds count: with the purchase, which shows what things really cost, or when the money came back, which matches a bank account. The app starts with the first and remembers the choice on the phone.

<img src="period-overview.png" width="260" alt="A month with its total, its Income and what is left, opened from a Category Group down to Transactions">
<img src="period-overview-year.png" width="260" alt="A year with a bar for each month">

## Rules

- A custom Period includes its first and last day.
- Refunds are always subtracted. A total can fall below zero, mostly when Refunds count on the day the money came back.
- Retired Categories count like any other.
- A [divided](../transactions/splitting.md) Expense is listed in each Category of its Parts, with only what counts there. So is a Refund of all of it.
- Bars show only spending, and count only the days inside the Period.
- What is left is Income minus spending, and can fall below zero.

## Out of scope

- Budgets, and comparing one Period with another.
- Filtering by User.

## References

- [Scenarios](period-overview.feature)
- Code: [overview](../../app/src/main/kotlin/io/github/filipbe/besave/overview)
