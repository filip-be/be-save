# Reviewing

BeSave cannot know what a payment to a new Merchant was for, and a wrong guess would spoil the Overview unnoticed. So it asks, but once for each Merchant and not for each payment.

## How it works

What waits for a Review is listed above the Transactions. New Merchants and Payers come first, those with the most Bank Transactions on top, so that the first decisions settle the most. BeSave [suggests](suggestions.md) what many of them are. Below them, by month, are the Bank Transactions that have to be decided one by one. Any User can review.

The Review of a Merchant shows all its payments that wait. The User picks a Category and saves, and all of them become Expenses in it. The next payments to that Merchant do so too. The Merchant is already there, unless a similar one is known, and the User can [pick or add](../merchants/managing-merchants.md) another one. A Payer is reviewed the same way, with a Category for Income. If the money only moved between the Users' accounts, they are all Own Transfers instead.

Each payment in the list can be opened, to see what the bank wrote and [what was bought](../orders/finding-orders.md) if BeSave knows it. If that one is different, such as a present, the User decides it separately: it gets another Category, is [divided](../transactions/splitting.md), or is dismissed. It is saved at once, and the others still wait for the Merchant's Category. Money from a new Payer is made a Refund there too. The Review says what opening one is for, also if only one waits.

A shop often has several names at the bank. If BeSave knows a Merchant with a similar name, the Review asks whether it is the same one. It also shows other new names that look similar, and the User ticks those that belong to this Merchant. See [Managing merchants](../merchants/managing-merchants.md). If the name does not say what was bought, the User switches on "Always ask me" there, and its payments are decided one by one.

These are decided one by one:

- Bank Transactions without a name or without an amount in PLN.
- Payments to a Merchant that always asks, such as a marketplace or a Payment Service, unless BeSave knows from an email who got the money.
- Money from a name that is also a Merchant's, new or known, because it is probably a Refund, and each Refund belongs to its own Expense. If the User says that it is an Income or an Own Transfer, the rest of the money from that name follows, and the form says how many before the User saves.

In such a Review, money that went out is an Expense or an Own Transfer. Money that came in is an Income, a Refund of an Expense the User picks, or an Own Transfer. Something that is already in the Ledger, such as an Expense typed in by hand, can be dismissed. Amount, day and the Merchant or Payer come from the bank, and the User can correct them. If the bank gives no name, the User picks a Merchant for an Expense and a Payer for an Income.

A decision can be changed later by editing the Transaction. BeSave then asks whether only this one is different or the next ones are too. In the second case, others of the same Merchant or Payer, also Parts, may have another Category. BeSave lists their Categories, with how many there are in each, and the User ticks the ones to change.

<img src="reviewing-list.png" width="260" alt="Three new Merchants and money back from Reserved to review, above the Transactions">
<img src="reviewing.png" width="260" alt="A Review of three payments to a new Merchant with their Category picked, and another new name that looks similar">
<img src="reviewing-separately.png" width="260" alt="One of those payments, opened to decide it separately">

## Rules

- Nothing counts in an Overview before its Review.
- Merchants and Payers with equally many Bank Transactions are listed by the newest one.
- A decision about a Merchant or Payer applies to its next ones, see [Importing](importing.md). What was decided separately, "only this one", dismissing and Refunds do not. So a Merchant that the User picks for one payment separately does not get the name at the bank.
- What still waits is settled by a decision too, whichever phone it waits on and whichever way the decision came, such as a new Category in the list of Merchants. A User's own decision about a Bank Transaction always counts more than that.
- A Merchant that BeSave knows is reviewed like a new one if it has no Category to give, such as a retired one.
- A payment to several sellers is listed with each of them that is new. It becomes one Expense once all of them have a Category. Deciding it separately decides all of it, and what the User says there about a seller applies to the next payments too.
- If such a payment waits in the Review of a seller, and the User decides otherwise than before, that goes from now on. To decide only that payment differently, the User opens it.
- A dismissed Bank Transaction does not come back. The app says so before the User confirms.
- Other Expenses or Incomes that were already decided change only if the User agrees. Each change is a new version, so it is in the History. Those typed in by hand count too. Nothing is offered without a name or for a Merchant that always asks.
- An Expense stays an Expense while it has Refunds, because they belong to it.
- Only the latest decision about a Bank Transaction counts, whoever made it. If Users decide differently while offline, the later one wins, so it is never counted twice.

## References

- [Scenarios](reviewing.feature)
- Code: [banks/reviewing](../../app/src/main/kotlin/io/github/filipbe/besave/banks/reviewing)
