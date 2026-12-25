Feature: History

  @id:transactions/history/shows-who-changed-what
  Scenario: Seeing who changed an Expense
    Given another User added an Expense of 50.00 PLN yesterday
    And I changed its amount to 55.00 PLN today
    When I look at the History of the Expense
    Then I see that the other User added it yesterday with 50.00 PLN
    And I see that I changed the amount from 50.00 PLN to 55.00 PLN today

  @id:transactions/history/keeps-edits-that-lost
  Scenario: Seeing an edit that lost to a later one
    Given an Expense of 50.00 PLN from yesterday
    And while we are offline, another User changes its amount to 60.00 PLN and I later change its note
    When our phones sync and I look at the History of the Expense
    Then I see that the other User changed the amount from 50.00 PLN to 60.00 PLN
    And I see that I changed only the note
