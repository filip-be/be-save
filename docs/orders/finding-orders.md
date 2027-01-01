# Finding Orders

A payment to Allegro says only "Allegro", and one through PayU says only "PayU". Almost every online payment leaves an email that says more.

## How it works

Each User can connect their own Gmail account in the settings, because a payment service writes to whoever paid. After each [import](../banks/importing.md), BeSave looks there for emails about payments that wait for a Review, whoever imported them. It goes by the amount and the days around the payment, and reads three kinds of them:

- **Confirmations from Allegro** name each seller, with the products bought there and what they cost. One email covers all sellers of a payment.
- **Payment Notices** from PayU, Przelewy24, Tpay and Autopay name the Merchant who gets the money, and mostly what the payment is for. If that is Allegro, BeSave goes on to its confirmation.
- **Emails of other shops** say what was bought, each in its own way. BeSave looks for them if the Merchant is new, always asks or has no name, and Allegro did not say what was bought. What a Payment Notice says is often only the number of an order.

What the first two say becomes the Order of the payment, and everyone sees it in the Review and later in the Expense. The money then went to the seller, not to Allegro or PayU. With one seller, the payment stays whole. With several, it is divided into one [Part](../transactions/splitting.md) for each.

- If all sellers are Merchants with a Category, the payment becomes an Expense without a Review, like any other payment to a known Merchant.
- Otherwise, it waits in the [Review](../banks/reviewing.md) of each new seller, with what was bought there. Once the last of them has a Category, the payment becomes an Expense.

A Payment Notice can name a marketplace such as OLX, and only the item instead of its seller. The payment is then decided by itself, and the Review shows the item.

An email of another shop may have the same amount only by chance. So the Review shows its sender, subject and text only on the phone whose Gmail has it, to help that User decide. Nothing of it becomes part of the Ledger, unless the User says that it is the right one and [keeps what was bought](../banks/suggestions.md). It is shown as plain text, so that nothing in it is loaded or can be tapped.

PayU also writes when money goes back, with the amount and day of the original payment. BeSave then suggests a [Refund](../transactions/refunds.md) of exactly that Expense to every User, and one of them confirms it. If there is no such Expense, or more than one, it is an ordinary Review. The bank may date the original payment up to three days later or one day earlier than PayU. The money can take days to arrive, so that email may be up to two weeks older.

If Google ends the permission, BeSave asks for it again with one tap, and catches up on what it missed.

<img src="finding-orders.png" width="260" alt="The Review of a new seller on Allegro, with what was bought there with each payment">
<img src="finding-orders-doubt.png" width="260" alt="A payment without a name, and the question whether it was for the Order in an email from Allegro">
<img src="finding-orders-expense.png" width="260" alt="An Expense divided between two sellers, with what was bought from each">

## Rules

- BeSave uses an Order by itself only if there is no doubt: the payment names Allegro or the service that sent the email, or that service's Payment Notice names Allegro, the amount paid is the same, the email is from three days before the payment to the day after it, no other email and no other payment fits, and Gmail confirms who sent it.
- Another payment also counts if a User has already decided it without an Order, because the email may be about that one. So does one for which the bank names the seller from the email. Emails that say exactly the same count as one and all belong to that payment. If another payment of that amount and time already has an Order that says the same, the User picks, because services can write twice about one payment. Other emails from the same sender, such as about a delivery, do not count.
- If the payment has no name, or several emails from Allegro or a service fit, or several payments fit one, BeSave offers what it found, and the User picks. Until then, it stays on the phone whose Gmail has it.
- An email that Gmail cannot confirm to be from Allegro or the service is left out. Gmail confirms it if the email is signed (DKIM) for their domain, or a part of it: `allegro.pl`, `payu.com`, `przelewy24.pl`, `tpay.com` or `autopay.pl`.
- Emails about one payment can be in the mailboxes of different Users, such as Allegro's in one and PayU's in another. What one phone finds is shared, and the other goes on from there.
- A phone looks only when its User opens BeSave, so a payment may wait until the User who paid has done so. Any User can review it before that.
- If the phones of two Users find different sellers for the same payment, the first Order stays. If they were offline, one that a User picked counts more than one that BeSave found, and otherwise the later one. An Expense that BeSave made from the other one goes away with it. If it has a Refund and BeSave could make no other Expense, it stays, and may name another seller than the Order. A User can correct the payment in its Review or later.
- Each email belongs to one payment, but a payment can have several, such as a Payment Notice and the shop's own.
- What counts is the amount that was paid, after coupons and other discounts. What a seller gets includes the delivery. If the sellers' amounts add up to something else than was paid, the difference is spread over them in proportion, and the last grosz goes to the seller who gets the most.
- BeSave does not look for emails of payments that are already decided.
- BeSave asks Gmail only for emails with the amount of a waiting payment, with each import and at most every six hours in between, until the last day on which they can arrive is over. For other shops, it looks from three days before the payment to two weeks after it, because some write only when they send the goods.
- The Order keeps the sellers' names, what was bought and the amounts. BeSave never keeps the email, and does not read out the sections with addresses and phone numbers. A shop can put such things into what a Payment Notice says that the payment was for, or into its own name. BeSave removes the email addresses, phone numbers, streets and postcodes that it recognises there, but cannot recognise all of them. Streets and postcodes stay in names, because they can be a part of them. To know which emails belong to a payment already, it keeps a code for each that says nothing about it.
- The phone remembers which searches are over, Gmail's internal numbers of the emails that a User may still have to look at, and the products that it found in emails of other shops. They are deleted with the connection to Gmail.
- The connection to Gmail stays on the phone of its User, and nobody else can use it. Orders are part of the Ledger.
- If BeSave does not understand an email from Allegro or one of the services, it says so, and the payment waits as it would without it. Its Review shows the email as text. PayU's email about money back, Tpay's and Autopay's are known only in Polish.
- Disconnecting Gmail keeps the Orders that were already found, and does not change what other Users connected.

## Out of scope

- Payments with Allegro Pay, whose repayments come later and with other amounts.
- Payments in other currencies than PLN.
- Other mail providers.

## References

- [Scenarios](finding-orders.feature)
- Code: [orders](../../app/src/main/kotlin/io/github/filipbe/besave/orders)
- [How to set it up](../infra/onboarding.md#12-let-besave-read-gmail)
- [ADR 0009: Read Orders from Gmail, on the phone](../adr/0009-read-orders-from-gmail-on-the-phone.md)
