# Bank accounts

Users have accounts at several banks, some of their own and some shared. Each User decides which of them BeSave imports from, without giving anyone their bank password.

## How it works

Before the first bank, each User registers once with Enable Banking, a licensed company that connects apps to banks. BeSave shows the steps and gives the User the certificate to upload there. The User then types the application's id into BeSave.

To connect a bank, the User picks it from a list and logs in on the bank's own page. BeSave then shows the accounts found there. For each one the User chooses whether to import from it, a name, and the date to start from, which begins as the first day of the current month.

All Users see the list of Bank Accounts and can rename them. The User who connected a Bank Account can pause its imports and turn them on again. BeSave says when a Bank Connection ends within a week or has ended, and the User renews it by logging in to the bank again.

<img src="bank-accounts-choose.png" width="260" alt="Two accounts found at a bank, one of them chosen, with a name and a starting date">
<img src="bank-accounts.png" width="260" alt="The Bank Accounts of all Users, one of which this phone imports from, and its Bank Connection">

## Rules

- The bank password is only ever typed on the bank's page. BeSave can read accounts but never move money.
- The key that opens a User's Bank Connections is created on their phone and cannot be copied from it. Bank Connections are never part of the Ledger.
- When several Users connect the same shared account, it is one Bank Account with one name.
- Renewing a Bank Connection keeps the names and starting dates, and imports what was missed as far back as the bank allows.
- BeSave asks to renew a Bank Connection only while it imports something through it, so not if all its Bank Accounts are paused.
- Signing out of BeSave ends the phone's Bank Connections. The Bank Accounts and everything imported stay in the Ledger.

## Out of scope

- Balances and savings ([#11](https://github.com/filip-be/be-save/issues/11)).
- Accounts that banks don't have to share, such as IKZE.
- Removing a Bank Account from the list.

## Try it by hand

The scenario `imports-from-a-real-bank` needs real accounts. Run it for every bank, on the phone of the User who owns the account.

1. Connect the bank and pick its account, with a starting date a week ago.
2. Compare the imported Bank Transactions with the bank's own app: none missing, none twice, with the same amounts and days.
3. Open the app again the next day and compare again.

## References

- [Scenarios](bank-accounts.feature)
- Code: [banks](../../app/src/main/kotlin/io/github/filipbe/besave/banks), [banks/bankaccounts](../../app/src/main/kotlin/io/github/filipbe/besave/banks/bankaccounts)
- [ADR 0007: Each phone reads its User's banks](../adr/0007-each-phone-reads-its-users-banks.md)
