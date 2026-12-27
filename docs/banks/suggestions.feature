Feature: Suggestions

  @id:banks/suggestions/accepts-with-one-tap
  Scenario: Agreeing with a Suggestion
    Given a payment to the new Merchant "Pizzeria Da Grasso" waits for a Review
    And BeSave is sure that it belongs to "Restauracje"
    When I accept the Suggestion in the list
    Then it is an Expense in "Restauracje", decided by me
    And the next payment to "Pizzeria Da Grasso" becomes one without a Review

  @id:banks/suggestions/offers-the-likely-ones
  Scenario: BeSave is not sure
    Given a payment waits for a Review and BeSave is not sure about its Category
    When I open it
    Then the three most likely Categories are offered first
    And none of them is picked yet

  @id:banks/suggestions/accepts-a-month
  Scenario: Accepting all sure Suggestions of a month
    Given in March, 12 payments have a sure Suggestion and 3 do not
    When I choose to accept the Suggestions of March
    Then I see the 12 with their Categories before I confirm
    And after that only the 3 wait for a Review

  @id:banks/suggestions/open-question
  Scenario Outline: A payment with an open question
    Given a payment to <name> waits for a Review, and BeSave would ask <question>
    When I look at the list
    Then it has no Suggestion to accept with one tap
    And accepting the Suggestions of its month leaves it out

    Examples:
      | name           | question                        |
      | "ZABKA POLSKA" | whether it is "Żabka"           |
      | "Shopee"       | whether to always ask about it  |

  @id:banks/suggestions/unsure-refund
  Scenario: Money back that fits no Expense exactly
    Given I spent 200.00 PLN at "Zalando" and 80.00 PLN from it wait for a Review
    When I look at the list
    Then BeSave suggests a Refund of that Expense, but not as a sure one

  @id:banks/suggestions/counts-only-once-accepted
  Scenario: A Suggestion that nobody accepted
    Given a payment waits for a Review with a sure Suggestion
    When I open the Overview
    Then the payment is not counted

  @id:banks/suggestions/what-it-is
  Scenario Outline: Suggesting what a Bank Transaction is
    Given <what> waits for a Review
    Then BeSave suggests <suggestion>

    Examples:
      | what                                                        | suggestion                      |
      | 80.00 PLN from "Zalando", where I spent 80.00 PLN           | a Refund of that Expense        |
      | 6,000.00 PLN from "ACME SP. Z O.O." with the text "Pensja"  | an Income in "Wynagrodzenie"    |
      | a payment with the text "Wypłata z bankomatu"               | an Own Transfer                 |

  @id:banks/suggestions/uses-the-kind-of-shop
  Scenario: The bank says what kind of shop it is
    Given the bank reports a card payment to "JAN KOWALSKI 0231" at a pharmacy
    When it is imported
    Then BeSave suggests "Leki"

  @id:banks/suggestions/own-categories
  Scenario: A Category that I added
    Given I added the Category "Kot" and retired "Leki"
    When BeSave suggests Categories
    Then "Kot" can be among them and "Leki" cannot

  @id:banks/suggestions/proposes-to-always-ask
  Scenario: A new marketplace
    Given a payment to the new Merchant "Shopee" waits for a Review
    And BeSave takes it for a marketplace
    When I open it
    Then "Always ask me" is switched on, and I can switch it off

  @id:banks/suggestions/works-without
  Scenario: Suggestions cannot be worked out
    Given BeSave cannot work out Suggestions on this phone
    When I open a payment that waits for a Review
    Then I can decide it as before
