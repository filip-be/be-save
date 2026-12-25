# BeSave

An expense tracking app. This file is the glossary of its domain terms.

## Language

**Ledger**:
The single shared record of everything both Members track. Both see and change all of it.
_Avoid_: Account, budget, household

**Member**:
One of the two people who share the Ledger.
_Avoid_: User, owner, guest

**Transaction**:
Money a Member spent or got back on a given day, in PLN, in exactly one Category. It is either an Expense or a Refund.
_Avoid_: Payment, entry, record

**Expense**:
A Transaction in which money was spent.
_Avoid_: Cost, purchase

**Refund**:
A Transaction in which money spent earlier came back. It lowers the totals of the day it arrived, not of the original Expense.
_Avoid_: Return, income, negative expense

**Shop**:
Where the money was spent or came back from, as the Member typed it.
_Avoid_: Merchant, payee, recipient, vendor

**Category**:
What a Transaction was for, such as Rent. It belongs to one Category Group.
_Avoid_: Subcategory, tag, label

**Category Group**:
A named set of Categories, such as Home. Transactions are never put directly in a group.
_Avoid_: Parent category, main category

**Retired Category**:
A Category that can no longer be picked for new Transactions but keeps its past ones.
_Avoid_: Deleted, archived, hidden

**Period**:
The days an Overview covers: a month, a year or a custom range that includes both its first and last day.
_Avoid_: Time frame, date filter

**Overview**:
What was spent in a Period, in total and by Category Group and Category. Refunds are subtracted.
_Avoid_: Report, dashboard, statistics
