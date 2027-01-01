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
    Given three payments to the new Merchant "Kino Muza"
    When I review "Kino Muza"
    Then I see all three before I decide
    And with the Category "Wyjścia", all three are Expenses in it
    And the next payment to "Kino Muza" becomes one without a Review

  @id:banks/reviewing/most-payments-first
  Scenario: What to review first
    Given 2 payments to "Kino Muza", 30 to "Piekarnia" and 12 from "Pracodawca", all of them new
    When I look at what waits for a Review
    Then "Piekarnia" is first, then "Pracodawca", then "Kino Muza", each with its number of Bank Transactions

  @id:banks/reviewing/decides-one-separately
  Scenario Outline: One payment to a new Merchant is different
    Given three payments to the new Merchant "Decathlon"
    When I open one of them in the Review of "Decathlon" and <decide otherwise>
    And I pick the Category "Hobby" for "Decathlon"
    Then that one is <result>, and the other two are Expenses in "Hobby"
    And the next payment to "Decathlon" becomes an Expense in "Hobby"

    Examples:
      | decide otherwise              | result                   |
      | give it the Category "Prezenty" | an Expense in "Prezenty" |
      | dismiss it                    | dismissed                |

  @id:banks/reviewing/separate-decision-teaches-nothing
  Scenario: Only one payment to a new Merchant is decided
    Given I decided one of three payments to the new Merchant "Decathlon" separately
    When another payment to "Decathlon" is imported
    Then it waits in the Review of "Decathlon" with the other two

  @id:banks/reviewing/reviews-a-payer
  Scenario Outline: Several transfers from the same new Payer
    Given three transfers from the new Payer "<name>"
    When I review "<name>" and say that they are <decision>
    Then all three are <decision>, and so is the next one

    Examples:
      | name        | decision                     |
      | Pracodawca  | an Income in "Wynagrodzenie" |
      | Moje konto  | an Own Transfer              |

  @id:banks/reviewing/similar-names-together
  Scenario: A new Merchant with several names
    Given payments to the new names "ZABKA Z1", "ZABKA Z2" and "Zabka Polska Fundacja"
    When I review "ZABKA Z1" and tick only "ZABKA Z2" of the similar names
    And I pick the Category "Zakupy spożywcze"
    Then the payments to both names are Expenses in it, at one Merchant
    And "Zabka Polska Fundacja" still waits for a Review

  @id:banks/reviewing/money-back-one-by-one
  Scenario Outline: Money from a Merchant
    Given Expenses at "Zalando", and three times money from "Zalando" that waits
    When I open one of them and say that it is <decision>
    Then <the others>

    Examples:
      | decision                | the others                                          |
      | a Refund of an Expense  | the other two still wait for a Review               |
      | an Income in "Odsetki"  | the other two are Incomes in "Odsetki" as well      |

  @id:banks/reviewing/settles-what-still-waits
  Scenario: Another User has decided about a Merchant that waits on my phone
    Given a payment to the new Merchant "Kino Muza" waits for a Review on my phone, which is offline
    When another User reviews "Kino Muza" for their own payments with the Category "Wyjścia" and our phones sync
    Then my payment is an Expense in "Wyjścia" without a Review

  @id:banks/reviewing/changes-others-if-asked
  Scenario Outline: A Merchant that belongs to another Category after all
    Given an imported Expense at "Decathlon" in "Ubrania i obuwie", and one in "Prezenty" that I typed in
    And <what> at "Decathlon"
    When I give it the Category "Hobby" from now on
    Then I am asked whether to change the others too, 1 in "Prezenty" and 1 in "Ubrania i obuwie"
    And if I tick only "Ubrania i obuwie", the one in "Prezenty" stays as it was
    And the change is in the History

    Examples:
      | what                          |
      | an earlier Expense            |
      | a payment waits for a Review  |

  @id:banks/reviewing/leaves-others-alone
  Scenario: Only this one is different
    Given two Expenses at "Decathlon" in "Ubrania i obuwie"
    When I move one of them to "Hobby" and say that only this one is different
    Then the other one is still in "Ubrania i obuwie"
    And the next payment to "Decathlon" becomes an Expense in "Ubrania i obuwie"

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
