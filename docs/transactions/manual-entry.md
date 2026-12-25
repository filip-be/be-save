# Manual entry

Members record a Transaction right after paying, often in a hurry, so an amount and a Category are enough.

## How it works

A Transaction has an amount, a date, a Category, and optionally a Shop and a note. It is an Expense unless the Member marks it as a Refund, and its date starts as today. The app remembers who added it.

Transactions are listed by date, newest first. Either Member can edit or delete any of them.

## Rules

- All amounts are in PLN, above zero, with at most two decimals. A Refund is also entered as a positive amount.
- The date is today or earlier.
- A Transaction keeps its Retired Category when it is edited, unless the Member picks another one.
- A deleted Transaction cannot be restored in the app.

## Out of scope

- Income, savings and other currencies.
- Repeating Transactions.

## References

- [Scenarios](manual-entry.feature)
