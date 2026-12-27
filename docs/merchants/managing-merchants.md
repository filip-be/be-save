# Managing merchants

Banks write the same shop in many ways, and each new spelling would be one more question. Users care about Żabka, not about which Żabka.

## How it works

A Merchant has a name that the Users choose, the names that banks use for it, and a Category for its next payments.

The first decision about a payment to a new name makes it a Merchant with that Category. If BeSave knows a Merchant with a similar name, the Review asks whether it is the same one. If the User agrees, the new name belongs to that Merchant for good, and the payment gets its Category.

When a User later picks another Category for a payment to a Merchant, BeSave asks whether only this one is different or the Merchant's Category changes from now on. In the second case, it also offers to change earlier ones, as described in [Reviewing](../banks/reviewing.md). It asks the same when the User picks another Merchant for an Expense. From now on, the name at the bank then belongs to that Merchant.

A list of all Merchants shows their Categories. There, Users rename a Merchant, change its Category, join it with another one, or take a name out of it again.

Some names do not say what was bought, such as Allegro or PayU. Their Merchants have "Always ask me" switched on. The Users can switch it on or off for every Merchant.

## Rules

- All Users share the Merchants.
- A name belongs to one Merchant, whatever its case. If Users put it into different ones while offline, the later decision counts.
- BeSave never joins names by itself.
- A Merchant is renamed only in the list of Merchants. In a Review or an edit, a User picks a Merchant or adds one.
- A name that was taken out belongs to nobody, so its next payment waits for a Review.
- The list leaves out Merchants that were joined with another one.
- For a payment through a Merchant that always asks, another Merchant is only for this one.
- Joining or renaming changes how past Expenses appear, but not their Categories.
- "Always ask me" is on from the start for the Payment Services that BeSave knows, see [Importing](../banks/importing.md). Such a Merchant has no Category, its payments are decided one by one, and nothing is learned from them.
- A Merchant whose Category is retired waits for a Review with its next payment.
- Merchants from before this feature need no work. Until a User decides about one again, BeSave repeats its last decision.
- An Income has a Payer, not a Merchant. BeSave repeats the last decision about a Payer.

## References

- [Scenarios](managing-merchants.feature)
