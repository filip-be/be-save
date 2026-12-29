# Splitting

One payment often covers things from different Categories, such as toilet paper from one seller on Allegro and coconut milk from another. A single Category would be wrong for a part of it.

## How it works

A User divides an Expense into two or more Parts, by hand or in a [Review](../banks/reviewing.md). Each Part has an amount, a Category and, if the User likes, a note. Its Merchant is the one of the whole Expense, unless the User [picks or adds](manual-entry.md) another one, which also gives the Part its Category as long as the User has picked none. In the same list they can go back to that of the whole Expense. Until the User picks otherwise, the first Part has the Category of the whole Expense. BeSave shows how much is left to divide, and offers it as the amount of a Part that has none yet.

The Expense stays one Transaction with the amount that the bank reported. The Transactions list it once, with the Categories of its Parts, and the Overview counts each Part in its own Category. Joining the Parts again gives the Expense one Category.

If an [email](../orders/finding-orders.md) says that several sellers were paid at once, BeSave divides the Expense by itself, one Part for each.

A Refund of a divided Expense belongs to one of its Parts or to the whole Expense. BeSave asks which, and suggests the Part with the same amount, or else the whole Expense. A Refund of the whole is spread over the Parts in proportion to what is left of each.

<img src="splitting-form.png" width="260" alt="An Expense divided into two Parts, and the rest offered as the amount of the second one">
<img src="splitting.png" width="260" alt="A payment to Allegro with a Part for each of two sellers, and a Refund of the first one">

## Rules

- The Parts add up to the amount of the Expense. It cannot be saved otherwise.
- A Part's amount is above zero.
- If the amount of the Expense changes, the User changes the Parts too. BeSave never does that by itself.
- A Part without a Merchant of its own was paid to the one of the whole Expense, and says nothing about it.
- Refunds of a Part together never exceed it, and all Refunds together never exceed the Expense. What is spread over the Parts takes the Refunds of single Parts into account first, whatever their dates. A Part cannot be made smaller than its Refunds, or be removed while it has any. Nor can the Parts be joined then.
- Refunds from before an Expense was divided belong to the whole. The User can edit them to pick a Part.
- If Users change the Parts and add a Refund while offline, and its Part is gone, the Refund belongs to the whole.
- Dividing a payment in the Review of its Merchant decides only that payment. A divided Expense says nothing about its Merchant's next payment, but a Part with a new Merchant of its own gives that one its Category.
- If the User gives a Part of a known Merchant another Category or Merchant, BeSave asks whether only this one is different or the next ones are too, as for a whole Expense. The same goes for another Merchant for a seller that an email named, because the seller's name then belongs there.
- Only Expenses can be divided.

## References

- [Scenarios](splitting.feature)
- Code: [transactions/splitting](../../app/src/main/kotlin/io/github/filipbe/besave/transactions/splitting)
