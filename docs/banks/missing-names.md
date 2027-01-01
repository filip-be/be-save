# Missing names

Some banks leave out who was paid in their list, such as Alior for BLIK payments. Without a name, BeSave cannot recognise a payment, and Users have to remember it. The bank often tells the name when asked about that one payment.

## How it works

Bank Transactions that have to be [reviewed one by one](reviewing.md) are listed by month. If some of a month have no name and their bank can be asked, the month has a button such as "Get 14 missing names". BeSave then asks the bank about them one by one. What becomes familiar through its name is handled like last time, as in an [import](importing.md). The rest waits for its Review, now with the others of its Merchant or Payer.

If the bank refuses, BeSave stops and offers a new login. After it, BeSave reads the list again, because the bank may call its payments something else by now, and goes on with that month. If the bank still refuses, BeSave says so and does not offer it again.

Some banks, such as Alior, tell names of payments older than about 90 days only soon after a login. So only a refusal within an hour of the login is final. After a later one, BeSave offers a login again.

<img src="missing-names.png" width="260" alt="Bank Transactions to review under the headings of two months, one of which has a button to get two missing names">

## Rules

- Importing itself never asks for names, because that takes one request for each payment.
- Each name is saved as soon as it arrives. After an interruption, another tap goes on with the rest.
- Only the phone that imported a Bank Transaction can ask for its name, and only while it has the Bank Connection. The names are part of the Ledger, so everyone sees them.
- Only the name is taken. If the bank does not know it either, BeSave does not ask again.
- If the bank cannot find a payment even after a new login, only that one stays without a name.
- A User's decision counts more than a name that arrives later.
- The name can be a Payment Service. Such a payment still waits for its Review.

## References

- [Scenarios](missing-names.feature)
- Code: [banks/missingnames](../../app/src/main/kotlin/io/github/filipbe/besave/banks/missingnames)
