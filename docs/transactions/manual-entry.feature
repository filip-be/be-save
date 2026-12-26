Feature: Manual entry

  @id:transactions/manual-entry/adds-an-expense-quickly
  Scenario: Adding an Expense with only an amount and a Category
    When I add an Expense of 42.50 PLN in "Zakupy spożywcze"
    Then it is in the Ledger with today's date
    And it shows that I added it

  @id:transactions/manual-entry/records-details
  Scenario: Adding an Expense with all details
    When I add an Expense of 120.00 PLN in "Paliwo" from yesterday with the Merchant "Orlen" and the note "Trip to the lake"
    Then the Ledger shows all of these details

  @id:transactions/manual-entry/suggests-known-merchants
  Scenario: Picking a Merchant that is already in the Ledger
    Given an Expense at the Merchant "Biedronka"
    When I add an Expense and type "bied" as its Merchant
    Then "Biedronka" is suggested
    And I can pick it for my Expense

  @id:transactions/manual-entry/suggests-each-merchant-once
  Scenario: Each Merchant is suggested once, the most used first
    Given an Expense at "Bar Biedra", two at "Biedronka" and one at "biedronka"
    When I type "bied" as the Merchant of a new Expense
    Then "Biedronka" is suggested first, and "Bar Biedra" second

  @id:transactions/manual-entry/edits-another-users-expense
  Scenario: Editing an Expense another User added
    Given an Expense of 50.00 PLN that another User added
    When I change its amount to 55.00 PLN
    Then the Ledger shows 55.00 PLN
    And it still shows that the other User added it

  @id:transactions/manual-entry/deletes-an-expense
  Scenario: Deleting an Expense
    Given an Expense of 50.00 PLN with a Refund of 20.00 PLN
    When I delete the Expense and confirm
    Then the Expense and its Refund are gone from the Ledger and from every Overview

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
  Scenario: Editing an Expense in a Retired Category
    Given an Expense in the Retired Category "Bilety"
    When I change its amount
    Then it is still in "Bilety"
