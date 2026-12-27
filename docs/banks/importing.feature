Feature: Importing

  Background:
    Given the Bank Accounts "Codzienne" and "Oszczędności"

  @id:banks/importing/does-the-same-as-last-time
  Scenario Outline: A familiar name is handled like last time
    Given the last <money> "<name>" was <earlier>
    When BeSave imports another <money> "<name>"
    Then it is <earlier> as well, marked with its Bank Account

    Examples:
      | money        | name       | earlier                     |
      | payment to   | Orlen      | an Expense in "Paliwo"      |
      | payment from | Pracodawca | an Income in "Wynagrodzenie" |
      | payment to   | Kantor     | an Own Transfer             |

  @id:banks/importing/names-the-bank
  Scenario: Seeing where a Transaction comes from
    Given an Expense that was imported from "Codzienne", my Bank Account at ING
    When I open it
    Then I see that it comes from "Codzienne" at ING

  @id:banks/importing/latest-decision-counts
  Scenario: Correcting an imported Expense changes the next one
    Given an imported Expense at "Decathlon" in "Ubrania"
    When I move it to "Hobby"
    And BeSave imports another payment to "Decathlon"
    Then the new Expense is in "Hobby"

  @id:banks/importing/unfamiliar-waits-for-review
  Scenario Outline: What BeSave cannot decide waits for a Review
    When BeSave imports <what>
    Then it waits for a Review
    And it is not in any Overview

    Examples:
      | what                                               |
      | a payment to a new Merchant                        |
      | a payment through a Payment Service used before    |
      | a payment whose last Category is retired           |
      | money back from a Merchant with an earlier Refund  |

  @id:banks/importing/transfer-between-bank-accounts
  Scenario: Moving money between Bank Accounts
    When I move 500.00 PLN from "Codzienne" to "Oszczędności" and both are imported
    Then each of them shows an Own Transfer of 500.00 PLN
    And no Overview changes

  @id:banks/importing/imports-each-once
  Scenario: Importing again adds nothing twice
    Given two payments of 12.00 PLN to "Piekarnia" on the same day were imported
    When BeSave imports again
    Then there are still exactly two of them

  @id:banks/importing/changed-details-do-not-duplicate
  Scenario: The bank changes how it identifies a payment
    Given an imported payment of 12.00 PLN to "Piekarnia"
    When the bank reports it under a new number and no longer under the old one
    Then it still appears once

  @id:banks/importing/corrected-day-does-not-duplicate
  Scenario: The bank corrects the day of a payment
    Given an imported payment of 12.00 PLN to "Piekarnia"
    When the bank reports it under the same number, but booked three days later
    Then it still appears once

  @id:banks/importing/equal-payments-stay-separate
  Scenario Outline: Paying the same amount twice on one day
    Given an imported payment of 12.00 PLN to "Piekarnia"
    And I paid 12.00 PLN there again on the same day
    When the bank reports both payments, the first one under <number>
    Then both of them are in the Ledger

    Examples:
      | number         |
      | its old number |
      | a new number   |

  @id:banks/importing/deleted-stays-deleted
  Scenario: A deleted Transaction does not come back
    Given I deleted an imported Expense
    When BeSave imports again
    Then the Expense is still gone and nothing waits for a Review

  @id:banks/importing/edits-survive-another-users-import
  Scenario: Another User imports the same later
    Given I imported an Expense from our shared account and changed its Category
    When another User imports from the same account
    Then the Expense keeps my Category

  @id:banks/importing/ignores-pending
  Scenario: A payment that is not booked yet
    Given a card payment that the bank shows as pending
    When BeSave imports
    Then the payment is not in the Ledger until the bank books it

  @id:banks/importing/converts-other-currencies
  Scenario: Paying in another currency
    Given the National Bank of Poland's last rate before 2026-11-16 was 4.2500 PLN for 1 EUR
    When BeSave imports a payment of 20.00 EUR from 2026-11-16
    Then its amount is 85.00 PLN
    And I can see that it was 20.00 EUR

  @id:banks/importing/one-bank-fails
  Scenario: One bank does not answer
    Given two connected banks, one of which does not answer
    When BeSave imports
    Then the other one is imported
    And I am told which one failed
    And what was missed is imported next time

  @id:banks/importing/bank-allows-no-more
  Scenario: The bank allows no more imports for now
    Given a bank that refuses because BeSave has asked too often
    When BeSave imports
    Then I am told that the bank allows no more for now
    And BeSave leaves the bank alone for six hours, unless I pull to refresh

  @id:banks/importing/payment-without-a-day
  Scenario: The bank does not say when a payment happened
    Given the bank reports a payment without any day, and another one as usual
    When BeSave imports
    Then the other one is imported
    And I am told that one was left out
    And it is imported once the bank reports its day

  @id:banks/importing/first-import-gets-everything
  Scenario Outline: A Starting Date long ago
    Given the Starting Date is 300 days ago and a payment was booked 299 days ago
    And the bank <allows>
    When I connect it and BeSave imports right after the login
    Then the payment is imported, and nothing from before the Starting Date

    Examples:
      | allows                                         |
      | shows as much as BeSave asks for               |
      | refuses to go back that far, but not to answer |

  @id:banks/importing/older-may-be-missing
  Scenario: The bank shows older payments only soon after a login
    Given the Starting Date is 300 days ago and the first import comes a day after the login
    When the bank leaves out older payments without saying so
    Then I am told that they may be missing
    And after I log in again, they are imported

  @id:banks/importing/nameless-waits-for-review
  Scenario: The bank does not say who was paid
    Given I decided that a cash withdrawal without a name was an Own Transfer
    When BeSave imports a bank fee without a name
    Then the fee waits for a Review

  @id:banks/importing/recognises-own-account-number
  Scenario: Another transfer to the same account of mine
    Given I decided that a transfer to an account that is not connected was an Own Transfer
    When BeSave imports another transfer to the same account number, without a name
    Then it is an Own Transfer as well

  @id:banks/importing/dated-when-paid
  Scenario Outline: The day of an imported Expense
    Given a card payment that the bank booked on 2026-12-02
    And the bank <reports> that I paid on 2026-11-30
    When BeSave imports it as an Expense
    Then the Expense is dated <day>

    Examples:
      | reports         | day        |
      | reports         | 2026-11-30 |
      | writes in the text of the payment | 2026-11-30 |
      | does not report | 2026-12-02 |

  @id:banks/importing/finds-the-name
  Scenario Outline: The bank does not name who was paid in the usual place
    Given a payment without a name, for which the bank reports <what>
    When BeSave imports it
    Then it is a payment to "<name>"

    Examples:
      | what                                                                                      | name         |
      | the address line "Kino Muza, Poznań"                                                      | Kino Muza, Poznań |
      | the text "Transakcja kartą debetową" and "Transakcja kartą debetową, DUMPLINGS PL"        | DUMPLINGS PL |
      | the text "SHOP Z1234 K.1 POL 12,34 PLN 2026-12-02 123456------1234 JAN KOWALSKI POZNAN"   | SHOP         |

  @id:banks/importing/currency-without-a-rate
  Scenario: A currency without a rate
    Given the National Bank of Poland has no rate for a currency
    When BeSave imports a payment in it and one in PLN
    Then the payment in PLN is imported as usual
    And the other one waits for a Review, where I type its amount in PLN
