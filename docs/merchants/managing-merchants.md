# Managing merchants

Banks write the same shop in many ways, and each new spelling would be one more question. Users care about Żabka, not about which Żabka.

## How it works

A Merchant has a name that the Users choose, the names that banks and [emails](../orders/finding-orders.md) use for it, and a Category for its next payments.

The [Review](../banks/reviewing.md) of a new name makes it a Merchant with a Category, for all its payments. If BeSave knows a Merchant with a similar name, the Review asks whether it is the same one, and begins without a Merchant until the User answers. If the User agrees, the new name belongs to that Merchant for good, and its payments get the Merchant's Category, even if this one gets another. If it is someone else, the new name becomes a Merchant of its own, unless the User picks or adds another one. Other new names that look similar are offered in the same Review, so that all of them can be joined at once.

A seller on a marketplace is a Merchant like any other, with one Category whatever it sells.

When a User later picks another Category for a payment to a Merchant, also for one typed in by hand, BeSave asks whether only this one is different or the Merchant's Category changes from now on. In the second case, it also offers to change earlier ones, as described in [Reviewing](../banks/reviewing.md). It asks the same when the User picks another Merchant for an Expense. In the second case, the name at the bank then belongs to that Merchant.

A list of all Merchants shows their Categories. There, Users rename a Merchant, change its Category, join it with another one, or take a name out of it again.

Some names do not say what was bought, such as Allegro or PayU. Their Merchants have "Always ask me" switched on. The Users can switch it on or off for every Merchant, already in its first Review.

<img src="managing-merchants-list.png" width="260" alt="All Merchants with their Categories, and Allegro, which always asks">
<img src="managing-merchants.png" width="260" alt="A Merchant with its Category and its names at the bank">
<img src="managing-merchants-similar.png" width="260" alt="A Review asks whether a new name is Biedronka">
<img src="managing-merchants-same.png" width="260" alt="The User has picked Biedronka, which gives its Category">
<img src="managing-merchants-someone-else.png" width="260" alt="The User has said that it is someone else, so the new name is the Merchant">

## Rules

- All Users share the Merchants.
- A name belongs to one Merchant, whatever its case. If Users put it into different ones while offline, the later decision counts.
- BeSave never joins names by itself.
- Every new Expense has a Merchant.
- A Merchant is renamed only in the list of Merchants. In a Review, an edit or a new Expense, a User picks a Merchant or adds one, see [Manual entry](../transactions/manual-entry.md).
- A Merchant that a User picks for a new name gets that name for good, whether BeSave asked about it or not, unless they decide only one payment [separately](../banks/reviewing.md).
- A name that was taken out belongs to nobody, and what was decided about it before no longer counts. So its next payment waits for a Review.
- "Only this one" does not undo what was decided before. The next payments still follow that.
- The list leaves out Merchants that were joined with another one.
- For a payment through a Merchant that always asks, another Merchant is only for this one. If an [email](../orders/finding-orders.md) names who got the money, that is its Merchant.
- Joining or renaming changes how past Expenses appear, but not their Categories.
- "Always ask me" is on from the start for the Payment Services that BeSave knows, see [Importing](../banks/importing.md). Such a Merchant has no Category, its payments are decided one by one unless an email names who got the money, and nothing is learned from them. If another name only happens to contain the name of such a service, a User takes it out there.
- A Merchant whose Category is retired waits for a Review with its next payment.
- Merchants from before this feature need no work. Until a User decides about one again, BeSave repeats its last decision. Names at the bank that a User corrected to the same one belong to one Merchant.
- An Income has a Payer, not a Merchant. BeSave repeats the last decision about a Payer that was not for only one payment.

## References

- [Scenarios](managing-merchants.feature)
- Code: [merchants](../../app/src/main/kotlin/io/github/filipbe/besave/merchants)
