Feature: Period overview

  Background:
    Given these Expenses
      | date       | amount | Category Group | Category         |
      | 2026-10-31 | 80.00  | Transport      | Paliwo           |
      | 2026-11-01 | 200.00 | Jedzenie       | Zakupy spożywcze |
      | 2026-11-15 | 300.00 | Osobiste       | Ubrania i obuwie |
      | 2026-11-30 | 60.00  | Jedzenie       | Restauracje      |
    And a Refund of 100.00 PLN on 2026-12-02 for the Expense in "Ubrania i obuwie"

  @id:overview/period-overview/opens-on-current-month
  Scenario: The Overview opens on the current month
    Given today is 2026-11-20
    When I open the Overview
    Then I see the total for November 2026

  @id:overview/period-overview/shows-a-month
  Scenario: Seeing a month
    When I look at November 2026
    Then the total is 460.00 PLN
    And I see "Jedzenie" with 260.00 PLN, then "Osobiste" with 200.00 PLN

  @id:overview/period-overview/shows-a-year-with-months
  Scenario: Seeing a year with its months
    When I look at the year 2026
    Then the total is 540.00 PLN
    And the bars show 80.00 PLN for October, 460.00 PLN for November and nothing for December

  @id:overview/period-overview/switches-when-refunds-count
  Scenario Outline: Choosing when Refunds count
    When I count Refunds <when>
    Then the total for November 2026 is <november>
    And the total for December 2026 is <december>

    Examples:
      | when                     | november   | december    |
      | with the purchase        | 460.00 PLN | 0.00 PLN    |
      | when the money came back | 560.00 PLN | -100.00 PLN |

  @id:overview/period-overview/remembers-when-refunds-count
  Scenario: The choice is remembered
    Given I count Refunds when the money came back
    When I open the app again
    Then Refunds still count when the money came back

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

  @id:overview/period-overview/shows-income-and-what-is-left
  Scenario: Seeing Income next to spending
    Given an Income of 1000.00 PLN on 2026-11-10 in "Wynagrodzenie"
    When I look at November 2026
    Then the total spent is still 460.00 PLN
    And the Income is 1000.00 PLN, and 540.00 PLN is left
    And I can open the Income down to that Transaction
