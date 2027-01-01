---
status: proposed
---

# A divided Expense stays one Transaction

One payment can cover several Categories. A Transaction made from a Bank Transaction has its id, and the latest decision about that id counts, so that Users who decide offline never count a payment twice. We therefore keep a divided Expense as one Transaction that holds its Parts, rather than making several Expenses.

## Considered Options

- **Several Expenses from one Bank Transaction**: the Overview, Refunds and History would need no change, but if two Users divided the same payment differently while offline, both sets would stay and count twice.

## Consequences

- Everything that asks for the Category or Merchant of an Expense has to look at its Parts.
- The latest version replaces all Parts at once. If two Users change different Parts while offline, only the later change counts, and the other is in the History.
- The Ledger's format version rises, so all phones need the update before they sync again.
