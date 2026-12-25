Feature: Refunds

  @id:transactions/refunds/refunds-part-of-an-expense
  Scenario: Getting part of the money back
    Given an Expense of 300.00 PLN in "Ubrania" from last month
    When I add a Refund of 100.00 PLN to it
    Then the Expense shows that 100.00 PLN of 300.00 PLN came back
    And the Refund is listed with today's date in "Ubrania"

  @id:transactions/refunds/refunds-an-expense-in-steps
  Scenario: Getting the rest of the money back later
    Given an Expense of 300.00 PLN with a Refund of 100.00 PLN
    When I add a Refund of 200.00 PLN to it
    Then the Expense shows that all of it came back

  @id:transactions/refunds/refuses-more-than-the-expense
  Scenario: More than the Expense cannot come back
    Given an Expense of 300.00 PLN with a Refund of 100.00 PLN
    When I add a Refund of 200.01 PLN to it
    Then I am told that at most 200.00 PLN can still be refunded
    And nothing is saved

  @id:transactions/refunds/refuses-expense-below-its-refunds
  Scenario: An Expense cannot become smaller than its Refunds
    Given an Expense of 300.00 PLN with a Refund of 100.00 PLN
    When I change the amount of the Expense to 99.99 PLN
    Then I am told that 100.00 PLN of it was already refunded
    And nothing is saved

  @id:transactions/refunds/refuses-date-before-the-expense
  Scenario: Money cannot come back before it was spent
    Given an Expense from yesterday
    When I add a Refund to it, dated two days ago
    Then I am told that the date is before the Expense
    And nothing is saved

  @id:transactions/refunds/refuses-expense-after-its-refunds
  Scenario: An Expense cannot be moved past its Refunds
    Given an Expense from a week ago with a Refund from yesterday
    When I change the date of the Expense to today
    Then I am told that money for it already came back yesterday
    And nothing is saved

  @id:transactions/refunds/returns-with-its-expense
  Scenario: Refunds return with an Expense that was deleted by mistake
    Given an Expense of 300.00 PLN with a Refund of 100.00 PLN
    And while we are offline, another User deletes the Expense and I later change its note
    When our phones sync
    Then each of us sees the Expense with its Refund of 100.00 PLN
