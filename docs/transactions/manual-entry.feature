Feature: Manual entry

  @id:transactions/manual-entry/adds-an-expense-quickly
  Scenario: Adding an Expense with only an amount and a Category
    When I add an Expense of 42.50 PLN in "Zakupy spożywcze"
    Then it is in the Ledger with today's date
    And it shows that I added it

  @id:transactions/manual-entry/records-details
  Scenario: Adding an Expense with all details
    When I add an Expense of 120.00 PLN in "Paliwo" from yesterday with the Shop "Orlen" and the note "Trip to the lake"
    Then the Ledger shows all of these details

  @id:transactions/manual-entry/records-a-refund
  Scenario: Recording a Refund
    Given an Expense of 300.00 PLN in "Ubrania" from last month
    When I add a Refund of 300.00 PLN in "Ubrania" today
    Then this month's total for "Ubrania" is lower by 300.00 PLN
    And last month's total does not change

  @id:transactions/manual-entry/edits-the-other-members-transaction
  Scenario: Editing a Transaction the other Member added
    Given an Expense of 50.00 PLN that the other Member added
    When I change its amount to 55.00 PLN
    Then the Ledger shows 55.00 PLN
    And it still shows that the other Member added it

  @id:transactions/manual-entry/deletes-a-transaction
  Scenario: Deleting a Transaction
    Given an Expense of 50.00 PLN
    When I delete it and confirm
    Then it is gone from the Ledger and from every Overview

  @id:transactions/manual-entry/refuses-wrong-amounts
  Scenario Outline: Amounts that cannot be right are refused
    When I add an Expense of <amount> PLN
    Then I am told what is wrong with the amount
    And nothing is saved

    Examples:
      | amount |
      | 0      |
      | -5     |
      | 1.234  |

  @id:transactions/manual-entry/refuses-future-dates
  Scenario: Dates in the future are refused
    When I add an Expense dated tomorrow
    Then I am told that the date cannot be in the future
    And nothing is saved

  @id:transactions/manual-entry/keeps-retired-category-when-edited
  Scenario: Editing a Transaction in a Retired Category
    Given an Expense in the Retired Category "Bilety"
    When I change its amount
    Then it is still in "Bilety"
