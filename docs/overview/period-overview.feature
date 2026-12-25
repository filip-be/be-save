Feature: Period overview

  Background:
    Given these Transactions
      | date       | kind    | amount | Category Group | Category         |
      | 2026-10-31 | Expense | 80.00  | Transport      | Paliwo           |
      | 2026-11-01 | Expense | 200.00 | Jedzenie       | Zakupy spożywcze |
      | 2026-11-15 | Expense | 300.00 | Osobiste       | Ubrania          |
      | 2026-11-30 | Expense | 60.00  | Jedzenie       | Restauracje      |
      | 2026-12-02 | Refund  | 300.00 | Osobiste       | Ubrania          |

  @id:overview/period-overview/opens-on-current-month
  Scenario: The Overview opens on the current month
    Given today is 2026-11-20
    When I open the Overview
    Then I see the total for November 2026

  @id:overview/period-overview/shows-a-month
  Scenario: Seeing a month
    When I look at November 2026
    Then the total is 560.00 PLN
    And I see "Osobiste" with 300.00 PLN, then "Jedzenie" with 260.00 PLN

  @id:overview/period-overview/shows-a-year-with-months
  Scenario: Seeing a year with its months
    When I look at the year 2026
    Then the total is 340.00 PLN
    And the bars show 80.00 PLN for October, 560.00 PLN for November and -300.00 PLN for December

  @id:overview/period-overview/custom-period-includes-both-ends
  Scenario: Seeing a custom Period
    When I look at the Period from 2026-10-31 to 2026-11-01
    Then the total is 280.00 PLN
    And the bars show 80.00 PLN for October and 200.00 PLN for November

  @id:overview/period-overview/opens-group-down-to-transactions
  Scenario: Finding out what is behind a total
    Given I look at November 2026
    When I open "Jedzenie" and then "Restauracje"
    Then I see the Expense of 60.00 PLN from 2026-11-30

  @id:overview/period-overview/shows-an-empty-period
  Scenario: A Period without Transactions
    When I look at January 2026
    Then I see that nothing was recorded
