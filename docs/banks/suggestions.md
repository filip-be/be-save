# Suggestions

Most of the work in a [Review](reviewing.md) is picking a Category for a Merchant that BeSave does not know yet. BeSave can usually tell what it might be, and the User only has to agree.

## How it works

Each new Merchant and Payer, and each Bank Transaction that is decided one by one, gets a Suggestion, worked out on the phone. The list shows it. If BeSave is sure, one tap accepts it, and for a Merchant or Payer that decides all its Bank Transactions. Otherwise the User opens it, and the Review offers the three most likely Categories first, with none of them picked.

A button such as "Accept 12 suggestions" lists the ones that BeSave is sure about, with how many Bank Transactions each decides, and saves them once the User confirms. While the list is open, no new ones join it, and those that change or are decided on another phone go away.

- **Money that went out** is suggested as an Expense with a Category, or as an Own Transfer.
- **Money that came in** from a known Merchant is suggested as a Refund of an earlier Expense there: the latest with the same amount, or else the latest that is large enough. Other money is suggested as an Income with a Category, or as an Own Transfer.

In the first Review of a new Merchant, "Always ask me" is already switched on if BeSave takes it for a marketplace or a Payment Service. The User can change it before saving.

BeSave goes by the name, by what the bank wrote, by the kind of shop if the bank reports it for a card payment, and by what was bought. It compares them with what each Category is for, see [Managing categories](../categories/managing-categories.md).

What was bought comes from the payment's [Order](../orders/finding-orders.md). If the Order does not say it and Gmail has an email of the shop, BeSave picks out the lines there that name products. The Review shows them, only on that phone. If it is the right email, the User opens the payment and keeps them in its Order, for everyone.

<img src="suggestions.png" width="260" alt="Three new Merchants, of which BeSave is sure about two, and money back from Reserved that it takes for a Refund">
<img src="suggestions-likely.png" width="260" alt="The Review of a new Merchant with the three most likely Categories">

### The model

BeSave does not send anything away to work out a Suggestion. It asks Basal 2.0 Mini, a small model for decisions that knows Polish, and runs it on the phone. The model gives a probability for each possible answer and never writes text of its own.

It takes 1.2 GB, so it is not part of the app. In the settings, the User downloads it once from a [GitHub release](../infra/onboarding.md#13-publish-the-model). Without Wi-Fi that costs nothing extra, for example over the mobile network, BeSave first asks whether to download it anyway. A download that stops goes on later where it was, and BeSave uses the file only after checking that it is the right one.

BeSave asks it in the background after each import and sync, first about what decides the most Bank Transactions, and frees its memory afterwards. That takes some seconds for each Merchant, and longer the more Categories there are for Expenses: on a PC, a question took 2.6 seconds with the 25 that BeSave starts with, not counting "Inne", 5 with 60 and 12 with 120. With hundreds, the model is also right less often. Suggestions appear in the list one by one, and what was worked out so far is kept if the User closes the app.

## Rules

- A Suggestion counts for nothing until a User accepts it. Then it is that User's decision, like any other Review.
- A Suggestion is sure only if the model was right often enough with equally sure ones when it was tried on the Users' own decisions.
- A Refund is sure only if a [refund notice](../orders/finding-orders.md) names its Expense, or if exactly one Expense at that Merchant has the same amount and no Refund yet. Each Expense is suggested for one Refund at a time.
- An Own Transfer is sure if the Users' last decision about the same account was one, whichever way the money went then.
- While a Review has a question to answer, its Suggestion is not sure, and the User has to open it: whether a name is a known Merchant, whether other new names belong to the same one, whether to always ask, who the Merchant or Payer is if the bank gives no name, or whether a known Merchant gets another Category.
- Money that may have come back from a shop is never sure to be an Income, because it can be a Refund of something that is not in the Ledger: money from a Merchant that fits no Expense, or from a name that may belong to a Merchant, known or new, and anything in "Inne przychody". That starter Category only means that it fits nowhere else, and the model puts nearly all refunds there.
- That protects only as long as "Inne przychody" is active and the only Category for everything else among those for Income. If it is retired, or there is another one like it, money back from a shop can be a sure Income: with it retired and "Sprzedaż rzeczy" added, 7 of 26 made-up refunds were. So keep it active.
- Nothing without an amount in PLN is sure.
- A Suggestion that is no longer the same when the User accepts it, for example because another User has decided or another payment has arrived, is not saved. BeSave shows what it suggests now.
- If BeSave is sure, the Review begins with that Category. One that a User picks counts more, and so does that of another Merchant that they pick.
- What was bought never changes the Category of a known Merchant. It is one shop, like a supermarket, whatever it sells this time.
- A Suggestion is worked out on the phone. The only thing that leaves it is the search in the User's own Gmail.
- What the Users have decided comes first. BeSave suggests only what [Importing](importing.md) does not recognise.
- Only active Categories are suggested, also those that Users added. The starter Category "Inne" is not, because it says nothing about a payment.
- The model takes at most 255 Categories in a question. If there are more for Expenses, not counting "Inne", BeSave suggests none of them.
- A payment to a Merchant that always asks gets a Category suggested only from what was bought, because its name says nothing.
- A payment without a name gets a Category suggested only if the bank reports the kind of shop or BeSave knows what was bought. If the bank's text says that it was a cash withdrawal or the like, BeSave suggests an Own Transfer.
- What a [Payment Notice](../orders/finding-orders.md) says that the payment was for counts as what was bought only at a marketplace such as OLX. Elsewhere, it is often just the number of an order.
- A payment to several sellers gets a Suggestion for each new one. It becomes an Expense once all of them have a Category.
- If several emails of shops fit a payment, or one fits payments to different names, BeSave uses none of them for a Suggestion.
- An email of a shop can have the same amount only by chance. So a Suggestion that goes by it is sure only if the name alone says the same.
- BeSave looks for products only in emails that it found for a payment anyway, at most three for each payment, and stops at a Merchant once it knows what is sold there or three payments said nothing. It asks the model about at most 40 lines of an email, those with a price or shortly before one. If the shop lists its products for programs, it takes them from there.
- What BeSave read in a shop's own email stays on the phone whose Gmail has it, and becomes part of the Ledger only if its User keeps it. The phone forgets it once the payment is decided, and when Gmail is disconnected.
- Suggestions are not part of the Ledger. Each phone works out its own, and does so again once the Categories change. Signing out deletes them.
- Without the model, BeSave still suggests Refunds, and Own Transfers by their account.
- If the phone cannot work them out, Reviews work as they do without them.

## References

- [Scenarios](suggestions.feature)
- [ADR 0010: Suggest with a small decision model on the phone](../adr/0010-suggest-with-a-small-decision-model-on-the-phone.md)
- Code: [banks/suggesting](../../app/src/main/kotlin/io/github/filipbe/besave/banks/suggesting)
