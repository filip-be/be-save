# Bank accounts

Users have accounts at several banks, some of their own and some shared. Each User decides which of them BeSave imports from, without giving anyone their bank password.

## How it works

Before the first bank, each User registers once with Enable Banking, a licensed company that connects apps to banks. BeSave shows the steps:

1. Copy the phone's certificate in BeSave, or save it as a file to take it to a computer.
2. In Enable Banking's [form for a new application](https://enablebanking.com/cp/applications), choose "Production" and "Generate outside the browser and import public certificate", paste the certificate and fill in the other fields. The form asks for a redirect URL, a description, an email address and the addresses of a privacy policy and terms. BeSave says what to enter in each, with a button to copy it. BeSave's [privacy policy](../privacy.html) and [terms](../terms.html) are pages of its own. Enable Banking [does not check](https://enablebanking.com/docs/faq/) the last three while an application reads only its owner's accounts.
3. Tap "Activate by linking accounts" there, choose Poland, the bank and "personal", and log in to the bank. Every account that BeSave should see has to be linked, not only one per bank. This only allows BeSave to see them. Connecting the bank in BeSave takes another login.
4. Type the application's ID into BeSave.

To connect a bank, the User picks it from a list and logs in on the bank's own page. The bank then sends the browser to [a small page of BeSave](login.html), which opens the app, or shows a button for it if the browser waits for a tap. BeSave then shows the accounts found there. Each row shows its currency if the bank reports one. Some banks, such as Revolut, list an account once per currency, and each of those is a Bank Account of its own. For each one the User chooses whether to import from it, and a name.

Before the first import, BeSave asks for the Starting Date, which begins as the first day of the current year. It is one for the whole app, so nobody is asked again, and all Users can change it in the list of Bank Accounts.

All Users see the list of Bank Accounts and can rename them. The User who connected a Bank Account can pause its imports and turn them on again. BeSave says when a Bank Connection ends within a week or has ended, and the User renews it by logging in to the bank again.

<img src="bank-accounts-registration.png" width="260" alt="The steps for registering with Enable Banking, with the certificate and what to enter in each field">
<img src="bank-accounts-choose.png" width="260" alt="Two accounts found at a bank, one of them chosen, with a name, and the Starting Date below">
<img src="bank-accounts.png" width="260" alt="The Bank Accounts of all Users, one of which this phone imports from, and its Bank Connection">

## Rules

- The bank password is only ever typed on the bank's page. BeSave can read accounts but never move money.
- The key that opens a User's Bank Connections is created on their phone and cannot be copied from it. Bank Connections are never part of the Ledger.
- The Starting Date is part of the Ledger. It is compared with the booking day, and Transactions typed in by hand can be older.
- With an earlier Starting Date, each phone's next import adds what is missing. With a later one, nothing is removed.
- When several Users connect the same shared account, it is one Bank Account with one name.
- Renewing a Bank Connection keeps the names, and imports what was missed as far back as the bank allows.
- Enable Banking leaves out accounts that are not linked there. If none is left, BeSave adds no Bank Connection, keeps the one that was being renewed, and tells the User to link the accounts first.
- If a renewal returns only some of the Bank Accounts, the others stay as they were, and BeSave names them. The User can allow access to them at the bank, link them at Enable Banking and log in again, or pause them, which ends the reminder.
- If the login does not work, BeSave shows the reason that the bank gave, unless the User cancelled it. The reason is shown as short, plain text, and only for a login that this phone has started.
- Banks are known by name. If one to renew is no longer in the list, the User picks it again under its new name. Its accounts are recognised by their numbers, so names and everything imported stay.
- If Enable Banking no longer knows a Bank Connection or its account, BeSave asks the User to log in to the bank again.
- BeSave asks to renew a Bank Connection only while it imports something through it, so not if all its Bank Accounts are paused.
- Signing out of BeSave ends the phone's Bank Connections. The Bank Accounts and everything imported stay in the Ledger.

## Out of scope

- Balances and savings ([#11](https://github.com/filip-be/be-save/issues/11)).
- Accounts that banks don't have to share, such as IKZE.
- Removing a Bank Account from the list.

## Try it by hand

The scenario `imports-from-a-real-bank` needs real accounts. Run it for every bank, on the phone of the User who owns the account.

1. Connect the bank and pick its account, with the Starting Date a week ago. Connect every currency that you use.
2. Compare the imported Bank Transactions with the bank's own app: none missing, none twice, with the same amounts and days.
3. Open the app again the next day and compare again.

## References

- [Scenarios](bank-accounts.feature)
- Code: [banks](../../app/src/main/kotlin/io/github/filipbe/besave/banks), [banks/bankaccounts](../../app/src/main/kotlin/io/github/filipbe/besave/banks/bankaccounts)
- [ADR 0007: Each phone reads its User's banks](../adr/0007-each-phone-reads-its-users-banks.md)
