# BeSave

An expense tracking app. This file is the glossary of its domain terms.

## Language

**Ledger**:
The single shared record of everything the Users track. Every User sees and can change all of it. The app's texts call it the transaction ledger, in Polish "rejestr transakcji".
_Avoid_: Account, budget, household

**User**:
A person who may open the Ledger.
_Avoid_: Member, owner, guest

**Administrator**:
The person who runs BeSave: sets it up, invites and removes Users and restores files. They use a separate account that cannot open the app.
_Avoid_: Admin, owner, operator

**Transaction**:
Money that a User spent, got back, received or moved on a given day, in PLN. It is an Expense, a Refund, an Income or an Own Transfer.
_Avoid_: Payment, entry, record

**Expense**:
Money spent at a Merchant, in exactly one Category unless it is divided into Parts.
_Avoid_: Cost, purchase

**Part**:
A share of one Expense with its own amount, Merchant and Category, such as what one seller got from a payment to Allegro. The Parts of an Expense add up to its amount.
_Avoid_: Split, item, position

**Refund**:
Money from one Expense that came back, in part or in full. It has its own date and shares the Category of its Expense, or of the Part it belongs to.
_Avoid_: Return, income, negative expense

**Income**:
Money received that is not a Refund, such as a salary, in one Category of the Income Group.
_Avoid_: Earnings, revenue, deposit

**Own Transfer**:
Money that only moved between the Users' own accounts or became cash. It is never counted in an Overview.
_Avoid_: Internal transfer, ignored transaction

**History**:
Every saved version of a Transaction, with who saved it and when.
_Avoid_: Journal, log, audit trail

**Merchant**:
Who an Expense or a Part was paid to, such as Biedronka, a landlord or a seller on Allegro. One Merchant can have many names at the banks, and a Category for its next payments. In Polish "kontrahent".
_Avoid_: Shop, payee, recipient, vendor

**Payer**:
Who an Income came from, such as an employer. In Polish "płatnik".
_Avoid_: Sender, source, employer

**Payment Service**:
A company that a payment goes through on its way to a Merchant, or a marketplace with many of them, such as PayU or Allegro. Its name does not say what the payment was for, so BeSave asks unless an Order says who got the money.
_Avoid_: Payment operator, intermediary

**Category**:
What an Expense was for, such as Rent, or what kind of Income it was, such as Salary. It belongs to one Category Group.
_Avoid_: Subcategory, tag, label

**Category Group**:
A named set of Categories, such as Home. Expenses are never put directly in a group.
_Avoid_: Parent category, main category

**Income Group**:
The one Category Group whose Categories are for Income. All others are for Expenses. In Polish "Przychody".
_Avoid_: Income category

**Retired Category**:
A Category that can no longer be picked for new Transactions but keeps its past ones.
_Avoid_: Deleted, archived, hidden

**Period**:
The days an Overview covers: a month, a year or a custom range that includes its first and last day.
_Avoid_: Time frame, date filter

**Overview**:
What was spent and received in a Period, in total and by Category Group and Category. Refunds are subtracted from what was spent, either on the day of their Expense or on the day the money came back.
_Avoid_: Report, dashboard, statistics

**Bank Account**:
An account at a bank whose transactions are imported into the Ledger, under a name the Users choose. If the bank lists an account once per currency, as Revolut does, each currency is a Bank Account of its own.
_Avoid_: Account, wallet

**Bank Connection**:
A User's permission, given at their bank, to import from the Bank Accounts they can open there. It lives on that User's phone and ends after a time the bank sets.
_Avoid_: Consent, session, link

**Bank Transaction**:
One movement of money as the bank reported it. It becomes a Transaction, either at once or in a Review, or it is dismissed.
_Avoid_: Statement line, raw transaction

**Starting Date**:
The first booking day that is imported, the same for every Bank Account and every User.
_Avoid_: Start date, import date

**Import**:
Bringing new Bank Transactions from a bank into the Ledger. Syncing, in contrast, is how phones exchange the Ledger.
_Avoid_: Bank sync, pull, fetch

**Review**:
A User deciding what Bank Transactions are, when BeSave cannot tell from earlier ones: all those of a new Merchant or Payer at once, or a single one.
_Avoid_: Approval, inbox, categorisation

**Suggestion**:
What BeSave thinks the waiting Bank Transactions of a new Merchant or Payer are, or a single one. It counts for nothing until a User accepts it in a Review.
_Avoid_: Guess, prediction, automatic category

**Trial Log**:
What BeSave writes down on one phone about how well it works while a User tries it out, without names or amounts.
_Avoid_: Debug log, journal, analytics

**Order**:
What one online payment was for, as an email says: who got how much and, if known, what was bought there.
_Avoid_: Purchase, basket, receipt

**Payment Notice**:
An email from a Payment Service that names who gets a payment and how much, or that money goes back.
_Avoid_: Confirmation, receipt
