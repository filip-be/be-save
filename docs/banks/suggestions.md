# Suggestions

Most of the work in a [Review](reviewing.md) is picking a Category for a Merchant that BeSave does not know yet. BeSave can usually tell what it might be, and the User only has to agree.

## How it works

Every Bank Transaction that waits for a Review gets a Suggestion, worked out on the phone. If BeSave is sure, the list shows it and one tap accepts it. Otherwise the three most likely Categories are offered to pick from.

Each month has a button such as "Accept 12 suggestions". It lists the ones that BeSave is sure about, and saves them once the User confirms.

- **Money that went out** is suggested as an Expense with a Category, or as an Own Transfer.
- **Money that came in** from a known Merchant is suggested as a Refund of an earlier Expense there: the latest with the same amount, or else the latest that is large enough. Other money is suggested as an Income with a Category, or as an Own Transfer.

In the first Review of a new Merchant, "Always ask me" is already switched on if BeSave takes it for a marketplace or a Payment Service. The User can change it before saving.

BeSave goes by the name, by what the bank wrote, and by the kind of shop if the bank reports it for a card payment. It compares them with what each Category is for, see [Managing categories](../categories/managing-categories.md).

## Rules

- A Suggestion counts for nothing until a User accepts it. Then it is that User's decision, like any other Review.
- A Suggestion is sure only if the model was right often enough with equally sure ones when it was tried on the Users' own decisions.
- A Refund is sure only if exactly one Expense at that Merchant has the same amount and no Refund yet. Each Expense is suggested for one Refund at a time.
- While a Review has a question to answer, whether a name is a known Merchant or whether to always ask, its Suggestion is not sure. The User has to open it.
- Nothing leaves the phone to work out a Suggestion.
- What the Users have decided comes first. BeSave suggests only what [Importing](importing.md) does not recognise.
- Only active Categories are suggested, also those that Users added.
- A payment to a Merchant that always asks gets no Category suggested, because its name says nothing.
- A payment without a name gets a Suggestion only if the bank reports the kind of shop.
- Suggestions are not part of the Ledger. Each phone works out its own.
- If the phone cannot work them out, Reviews work as they do without them.

## References

- [Scenarios](suggestions.feature)
