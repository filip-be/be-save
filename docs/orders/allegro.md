# Allegro

A payment to Allegro says only "Allegro". The confirmation email says what was bought, from whom and for how much.

## How it works

A User connects their Gmail account in the settings. With each [import](../banks/importing.md), BeSave then looks there for Allegro's confirmation emails and saves the Orders it finds in the Ledger.

BeSave matches an Order to the payment to Allegro with the same amount, made on the same day or up to three days later. The Review of that payment shows what was bought. With one seller, the Expense stays whole and the seller is its Merchant. With several, it is already divided into one [Part](../transactions/splitting.md) for each, and each seller is the Merchant of theirs. A seller that the Users know brings its Category. For others, BeSave makes a [Suggestion](../banks/suggestions.md) from the items.

Google ends the permission after a week. BeSave then asks for it again with one tap, and catches up on what it missed.

## Rules

- A payment with an Order still waits for its Review. The Suggestion counts as sure only if it is sure for every Part.
- If several Orders or payments fit each other, BeSave does not choose. The User picks the Order in the Review.
- A payment without a name, or through another Payment Service such as PayU, can also be for an Order. BeSave then only offers it, because it could be for something else.
- Which Order a payment was for is saved with the Expense, so it stays the same on all phones. Each Order belongs to one payment.
- Delivery belongs to the seller it was paid to. A discount on the whole Order is spread over the sellers in proportion.
- If an Order arrives after its payment was decided, the Expense offers it. It changes nothing before the User agrees.
- BeSave asks Gmail only for emails from Allegro since the [Starting Date](../banks/bank-accounts.md). It keeps the Order and never the email.
- The connection to Gmail stays on the phone. Orders are part of the Ledger, so every User sees them.
- If BeSave does not understand an email, it says so and leaves it out.
- Disconnecting Gmail keeps the Orders that were already found.

## Out of scope

- Payments with Allegro Pay, whose repayments come later and with other amounts.
- Other shops and marketplaces, and other mail providers.

## References

- [Scenarios](allegro.feature)
