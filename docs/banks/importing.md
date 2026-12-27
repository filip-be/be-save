# Importing

Users want their spending in BeSave without typing it in, and a bank already knows most of it.

## How it works

BeSave imports when the app is opened, at most every six hours, and whenever the User pulls to refresh. Each new Bank Transaction becomes part of the Ledger, marked with its Bank Account.

BeSave does with it what the Users did last time with the same Merchant or Payer. If the last payment to Orlen was an Expense in "Paliwo", the new one is too. If the last transfer to a savings account was an Own Transfer, so is the next. Money moved between two Bank Accounts is always an Own Transfer, shown once on each. Everything else waits for a [Review](reviewing.md).

An imported Transaction shows its Bank Account and the bank, what the bank wrote about it, and the original amount if it was not in PLN. It can be edited and deleted like any other.

<img src="importing.png" width="260" alt="An imported Expense with its Bank Account, the original amount in EUR, what the bank wrote and its History">

## Rules

- Each Bank Transaction is imported once, even if several Users import from the same Bank Account or the bank later gives it a new number or corrects its booking day by up to two weeks. It then keeps the day it was imported with. If the bank changes both at once, BeSave cannot tell it from a new one, and the User dismisses it in the Review. Equal payments on one day stay separate: BeSave always has as many of them as the bank reports, even under one number. Once its Transaction is deleted, it does not come back.
- Only what the bank has booked is imported, so a card payment appears after a day or a few. It is still dated on the day the User paid, or on the booking day if the bank does not report the other. Some banks write that day only into the text of a card payment, and BeSave finds it there.
- Banks put the name of the other side in different places. BeSave takes the first that there is: the name itself, the first line of the address, or the shop in the text of a card payment, without the number of its branch. It never guesses from a text of another form, so such a Bank Transaction has no name. The User can then [ask the bank for it](missing-names.md).
- If the bank reports a booked payment without any day, BeSave imports the others and says that it left one out. It is imported once the bank reports its day.
- Nothing booked before the [Starting Date](bank-accounts.md) is imported.
- "The same" Merchant or Payer has the same name, whatever its case, and the money goes in the same direction. The Users' latest decision counts, also one made by hand. Correcting an imported Transaction therefore changes what happens to the next one. If a User corrected a name, the next one gets the corrected name too.
- An Own Transfer is also recognised by the other account's number. Without that, a Bank Transaction that names nobody, such as a fee, always waits for a Review.
- A payment through a Payment Service always waits for a Review, because each one can be for something else. BeSave knows the marketplaces AliExpress, Allegro, Amazon, OLX, Temu and Vinted, and also Autopay, PayPro (Przelewy24), PayU and Tpay, whatever the case and also inside a longer name.
- A Refund is never recognised by itself, because it needs its Expense. A Retired Category is not used again either. Both wait for a Review.
- Amounts in other currencies are converted with the latest average rate that the National Bank of Poland published before the day of the Transaction. The User can correct the result. For a payment dated ahead, that is the latest rate on the day of the import, and it stays. If the bank has no rate for a currency, the Bank Transaction waits for a Review, where the User types the amount in PLN.
- BeSave does not look for an Expense that was already typed in by hand. The User removes one of the two.
- An import starts by syncing the Ledger, so that Users who share a Bank Account don't decide the same things twice.
- If one bank fails, the others are still imported, and BeSave says which one failed. If the bank wants something from the User first, BeSave sends them to the bank's own app.
- Many banks allow only four imports a day while no User is there, and some none at all. BeSave imports only while it is open, so it tells the bank that its User is present. That takes the phone's public IP address, which the phone does not know, so BeSave asks a service of Amazon for it at each import and stores it nowhere. Amazon learns only that this address asked. Without an answer, BeSave imports without that proof. When a bank allows no more, BeSave says so and leaves it alone for six hours, unless the User pulls to refresh.
- The first import of a Bank Account runs right after the login and goes back to the Starting Date. If the bank refuses to go back that far, BeSave takes everything that it does give.
- Some banks show payments older than about 90 days only soon after a login, and leave them out later without saying so. If BeSave reads such a period for the first time more than an hour after the login, it says that older payments may be missing and offers a new login. It then reads that period again.
- Later imports look at the last two weeks before the previous import again, for what the bank booked late.

## Out of scope

- Importing while the app is closed.
- Guessing the Category of a new Merchant ([#6](https://github.com/filip-be/be-save/issues/6)), or joining spellings of one Merchant ([#10](https://github.com/filip-be/be-save/issues/10)).

## References

- [Scenarios](importing.feature)
- Code: [banks/importing](../../app/src/main/kotlin/io/github/filipbe/besave/banks/importing)
