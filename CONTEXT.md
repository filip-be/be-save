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
Money a User spent or got back on a given day, in PLN. It is either an Expense or a Refund.
_Avoid_: Payment, entry, record

**Expense**:
Money spent, in exactly one Category.
_Avoid_: Cost, purchase

**Refund**:
Money from one Expense that came back, in part or in full. It has its own date and shares the Category of its Expense.
_Avoid_: Return, income, negative expense

**History**:
Every saved version of a Transaction, with who saved it and when.
_Avoid_: Journal, log, audit trail

**Merchant**:
Who an Expense was paid to, such as Biedronka or a landlord. In Polish "kontrahent".
_Avoid_: Shop, payee, recipient, vendor

**Category**:
What an Expense was for, such as Rent. It belongs to one Category Group.
_Avoid_: Subcategory, tag, label

**Category Group**:
A named set of Categories, such as Home. Expenses are never put directly in a group.
_Avoid_: Parent category, main category

**Retired Category**:
A Category that can no longer be picked for new Expenses but keeps its past ones.
_Avoid_: Deleted, archived, hidden

**Period**:
The days an Overview covers: a month, a year or a custom range that includes its first and last day.
_Avoid_: Time frame, date filter

**Overview**:
What was spent in a Period, in total and by Category Group and Category. Refunds are subtracted, either on the day of their Expense or on the day the money came back.
_Avoid_: Report, dashboard, statistics
