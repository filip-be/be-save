# Reviewing

BeSave cannot know what a payment to a new Merchant was for, and a wrong guess would spoil the Overview unnoticed. So it asks.

## How it works

Bank Transactions that wait for a Review are listed above the Transactions, with how many there are. Any User can open one and see what the bank wrote about it.

- Money that went out is an Expense, for which the User picks a Category, or an Own Transfer.
- Money that came in is an Income, a Refund of an Expense the User picks, or an Own Transfer.
- Something that is already in the Ledger, such as an Expense typed in by hand, can be dismissed.

Amount, day and Merchant come from the bank, and the User can correct them. If other waiting Bank Transactions have the same name and direction, they are decided the same way at once. Those without a name, those through a Payment Service, and those without an amount in PLN are decided one by one.

A decision can be changed later by editing the Transaction, which changes only that one.

<img src="reviewing-list.png" width="260" alt="Two Bank Transactions to review above the Transactions">
<img src="reviewing.png" width="260" alt="A Review of a card payment that becomes an Expense, with its Category picked">

## Rules

- Nothing counts in an Overview before its Review.
- A decision applies to the next ones with the same name, see [Importing](importing.md). Dismissing and Refunds do not.
- A dismissed Bank Transaction does not come back. The app says so before the User confirms.
- An Expense stays an Expense while it has Refunds, because they belong to it.
- Only the latest decision about a Bank Transaction counts, whoever made it. If Users decide differently while offline, the later one wins, so it is never counted twice.

## Out of scope

- Dividing one Bank Transaction between several Categories.

## References

- [Scenarios](reviewing.feature)
- Code: [banks/reviewing](../../app/src/main/kotlin/io/github/filipbe/besave/banks/reviewing)
