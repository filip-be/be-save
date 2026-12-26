# Importing

Users want their spending in BeSave without typing it in, and a bank already knows most of it.

## How it works

BeSave imports when the app is opened, at most every six hours, and whenever the User pulls to refresh. Each new Bank Transaction becomes part of the Ledger, marked with its Bank Account.

BeSave does with it what the Users did last time with the same Merchant or Payer. If the last payment to Orlen was an Expense in "Paliwo", the new one is too. If the last transfer to a savings account was an Own Transfer, so is the next. Money moved between two Bank Accounts is always an Own Transfer, shown once on each. Everything else waits for a [Review](reviewing.md).

An imported Transaction shows its Bank Account, what the bank wrote about it, and the original amount if it was not in PLN. It can be edited and deleted like any other.

<img src="importing.png" width="260" alt="An imported Expense with its Bank Account, the original amount in EUR, what the bank wrote and its History">

## Rules

- Each Bank Transaction is imported once, even if several Users import from the same Bank Account or the bank gives it a new number later. Equal payments on one day stay separate: BeSave always has as many of them as the bank reports. Once its Transaction is deleted, it does not come back.
- Only what the bank has booked is imported, so a card payment appears after a day or a few. It is still dated on the day the User paid, or on the booking day if the bank does not report the other.
- The starting date of a Bank Account is compared with the booking day.
- "The same" Merchant or Payer has the same name, whatever its case, and the money goes in the same direction. The Users' latest decision counts, also one made by hand. Correcting an imported Transaction therefore changes what happens to the next one. If a User corrected a name, the next one gets the corrected name too.
- An Own Transfer is also recognised by the other account's number. Without that, a Bank Transaction that names nobody, such as a fee, always waits for a Review.
- A Refund is never recognised by itself, because it needs its Expense. A Retired Category is not used again either. Both wait for a Review.
- Amounts in other currencies are converted with the latest average rate that the National Bank of Poland published before the day of the Transaction. The User can correct the result. If the bank has no rate for a currency, the Bank Transaction waits for a Review, where the User types the amount in PLN.
- BeSave does not look for an Expense that was already typed in by hand. The User removes one of the two.
- An import starts by syncing the Ledger, so that Users who share a Bank Account don't decide the same things twice.
- If one bank fails, the others are still imported, and BeSave says which one failed.

## Out of scope

- Importing while the app is closed.
- Guessing the Category of a new Merchant ([#6](https://github.com/filip-be/be-save/issues/6)), or joining spellings of one Merchant ([#10](https://github.com/filip-be/be-save/issues/10)).

## References

- [Scenarios](importing.feature)
- Code: [banks/importing](../../app/src/main/kotlin/io/github/filipbe/besave/banks/importing)
