Feature: Reviewing

  @id:banks/reviewing/becomes-an-expense
  Scenario: A payment to a new Merchant becomes an Expense
    Given a payment of 45.00 PLN to "Kino Muza" waits for a Review
    When I pick the Category "Wyjścia"
    Then the Ledger has an Expense of 45.00 PLN at "Kino Muza" in "Wyjścia", marked with its Bank Account
    And nothing waits for a Review

  @id:banks/reviewing/incoming-money
  Scenario Outline: Deciding what incoming money is
    Given an Expense of 200.00 PLN at "Zalando"
    And 80.00 PLN from "Zalando" waits for a Review
    When I say that it is <decision>
    Then <result>

    Examples:
      | decision                  | result                                         |
      | a Refund of that Expense  | the Expense shows that 80.00 PLN came back     |
      | an Income in "Odsetki"    | the Overview shows 80.00 PLN more Income       |
      | an Own Transfer           | it is among the Transactions but not counted   |

  @id:banks/reviewing/decides-all-with-the-same-name
  Scenario: Several payments to the same new Merchant
    Given three payments to "Kino Muza" wait for a Review
    When I pick the Category "Wyjścia" for one of them
    Then all three are Expenses in "Wyjścia"

  @id:banks/reviewing/decides-payment-services-one-by-one
  Scenario: Several payments through the same Payment Service
    Given two payments to "PayPro S.A." wait for a Review
    When I pick the Category "Hobby" for one of them
    Then the other one still waits for a Review

  @id:banks/reviewing/dismisses-what-is-already-there
  Scenario: Dismissing a payment that I typed in earlier
    Given I added an Expense by hand and its Bank Transaction waits for a Review
    When I dismiss the Bank Transaction and confirm
    Then the Ledger has the Expense once
    And the Bank Transaction does not come back with the next import

  @id:banks/reviewing/changes-an-earlier-decision
  Scenario: Changing an earlier decision
    Given an imported Expense that was really an Own Transfer
    When I change it to an Own Transfer
    Then it is no longer counted in the Overview
    And the Ledger has it once

  @id:banks/reviewing/any-user-reviews
  Scenario: Another User reviews what I imported
    Given I imported a Bank Transaction that waits for a Review
    When another User decides that it is an Expense and our phones sync
    Then I see the Expense and that the other User decided it

  @id:banks/reviewing/later-decision-wins
  Scenario Outline: Two Users decide differently while offline
    Given a Bank Transaction waits for a Review on both our phones, which are offline
    And I decide that it is an Expense
    And another User later <decides otherwise>
    When our phones sync, in any order
    Then each of us sees only <what counts>

    Examples:
      | decides otherwise                  | what counts            |
      | decides that it is an Own Transfer | the Own Transfer       |
      | dismisses it                       | that it is dismissed   |
