# Suggestions

Most of the work in a [Review](reviewing.md) is picking a Category for a Merchant that BeSave does not know yet. BeSave can usually tell what it might be, and the User only has to agree.

## How it works

Each new Merchant and Payer, and each Bank Transaction that is decided one by one, gets a Suggestion, worked out on the phone. If BeSave is sure, the list shows it and one tap accepts it. For a Merchant or Payer, that decides all its Bank Transactions. Otherwise the three most likely Categories are offered to pick from.

A button such as "Accept 12 suggestions" lists the ones that BeSave is sure about, with how many Bank Transactions each decides, and saves them once the User confirms.

- **Money that went out** is suggested as an Expense with a Category, or as an Own Transfer.
- **Money that came in** from a known Merchant is suggested as a Refund of an earlier Expense there: the latest with the same amount, or else the latest that is large enough. Other money is suggested as an Income with a Category, or as an Own Transfer.

In the first Review of a new Merchant, "Always ask me" is already switched on if BeSave takes it for a marketplace or a Payment Service. The User can change it before saving.

BeSave goes by the name, by what the bank wrote, by the kind of shop if the bank reports it for a card payment, and by what was bought. It compares them with what each Category is for, see [Managing categories](../categories/managing-categories.md).

What was bought comes from the payment's [Order](../orders/finding-orders.md). If the Order does not say it and Gmail has an email of the shop, BeSave picks out the lines there that name products. The Review shows them. If it is the right email, the User can keep them in the Order of the payment.

### The model

BeSave does not send anything away to work out a Suggestion. It asks Basal 2.0 Mini, a small model for decisions that knows Polish, and runs it on the phone. The model gives a probability for each possible answer and never writes text of its own.

It takes 1.2 GB, so it is not part of the app. The User downloads it once from a [GitHub release](../infra/onboarding.md#13-publish-the-model). Without Wi-Fi that costs nothing extra, for example over the mobile network, BeSave first asks whether to download it anyway. A download that stops goes on later where it was, and BeSave uses the file only after checking that it is the right one.

As long as BeSave makes no Suggestions, the settings have a trial. It asks the model about each Merchant, Payer and Own Transfer that the Users have already decided, and counts how often it is right. It also counts how many card payments come with the kind of shop. On a phone with Gemini Nano, the User can tap a button to see what it would write about five made-up new Categories, such as "Kot". These drafts are only shown: none is saved, and the texts of the Ledger's own Categories stay as they are. The trial changes nothing and sends nothing.

Where an Order says what was bought, the trial asks about that. If the User has connected Gmail, it can also look for products in the emails of shops, about payments to up to five new Merchants, and shows on that phone which lines the model takes for them. For that, BeSave reads at most 20 emails each time, and none about a payment for which it found more than three. Only lines with a price, or shortly before one, are asked about.

## Rules

- A Suggestion counts for nothing until a User accepts it. Then it is that User's decision, like any other Review.
- A Suggestion is sure only if the model was right often enough with equally sure ones when it was tried on the Users' own decisions.
- A Refund is sure only if a [refund notice](../orders/finding-orders.md) names its Expense, or if exactly one Expense at that Merchant has the same amount and no Refund yet. Each Expense is suggested for one Refund at a time.
- While a Review has a question to answer, whether a name is a known Merchant or whether to always ask, its Suggestion is not sure. The User has to open it.
- What was bought never changes the Category of a known Merchant. It is one shop, like a supermarket, whatever it sells this time.
- A Suggestion is worked out on the phone. The only thing that leaves it is the search in the User's own Gmail.
- What the Users have decided comes first. BeSave suggests only what [Importing](importing.md) does not recognise.
- Only active Categories are suggested, also those that Users added. The starter Category "Inne" is not, because it says nothing about a payment.
- A payment to a Merchant that always asks gets a Category suggested only from what was bought, because its name says nothing.
- A payment without a name gets a Suggestion only if the bank reports the kind of shop or BeSave knows what was bought.
- If several emails of shops fit a payment, BeSave uses none of them for a Suggestion.
- What BeSave read in a shop's own email stays on the phone whose Gmail has it, and becomes part of the Ledger only if its User keeps it.
- Suggestions are not part of the Ledger. Each phone works out its own.
- If the phone cannot work them out, Reviews work as they do without them.

## References

- [Scenarios](suggestions.feature)
- Code: [banks/suggesting](../../app/src/main/kotlin/io/github/filipbe/besave/banks/suggesting)
