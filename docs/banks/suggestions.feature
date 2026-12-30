Feature: Suggestions

  @id:banks/suggestions/accepts-with-one-tap
  Scenario: Agreeing with a Suggestion
    Given two payments to the new Merchant "Pizzeria Da Grasso" wait for a Review
    And BeSave is sure that it belongs to "Restauracje"
    When I accept the Suggestion in the list
    Then both are Expenses in "Restauracje", decided by me
    And the next payment to "Pizzeria Da Grasso" becomes one without a Review

  @id:banks/suggestions/offers-the-likely-ones
  Scenario: BeSave is not sure
    Given a new Merchant waits for a Review and BeSave is not sure about its Category
    When I open it
    Then the three most likely Categories are offered first
    And none of them is picked yet

  @id:banks/suggestions/accepts-all-sure-ones
  Scenario: Accepting all sure Suggestions
    Given 12 new Merchants have a sure Suggestion and 3 do not
    When I choose to accept the Suggestions
    Then I see the 12 with their Categories and numbers of payments before I confirm
    And after that only the 3 wait for a Review

  @id:banks/suggestions/open-question
  Scenario Outline: A payment with an open question
    Given a payment to <name> waits for a Review, and BeSave would ask <question>
    When I look at the list
    Then it has no Suggestion to accept with one tap
    And accepting all sure Suggestions leaves it out

    Examples:
      | name           | question                        |
      | "ZABKA POLSKA" | whether it is "Żabka"           |
      | "Shopee"       | whether to always ask about it  |

  @id:banks/suggestions/payment-without-a-name
  Scenario Outline: BeSave does not know whose name to save
    Given <what> waits for a Review
    When I look at the list
    Then BeSave suggests <Category>, but not to accept with one tap
    And when I open it, I have to pick a <name>

    Examples:
      | what                                                                     | Category  | name     |
      | a payment without a name that the bank says was at a petrol station      | "Paliwo"  | Merchant |
      | money that came in without a name, for which the bank wrote "Odsetki"    | "Odsetki" | Payer    |

  @id:banks/suggestions/similar-new-names
  Scenario: Two new names that may be one Merchant
    Given payments to the new names "KINO MUZA" and "KINO MUZA BAR" wait for a Review
    When I look at the list
    Then neither has a Suggestion to accept with one tap, because they may belong together

  @id:banks/suggestions/changed-meanwhile
  Scenario: Another User was faster
    Given a payment waits on my phone with a sure Suggestion
    And another User has decided about it, which my phone receives while I look at the Suggestions
    When I accept the Suggestions
    Then the other User's decision stays

  @id:banks/suggestions/unsure-refund
  Scenario: Money back that fits no Expense exactly
    Given I spent 200.00 PLN at "Zalando" and 80.00 PLN from it wait for a Review
    When I look at the list
    Then BeSave suggests a Refund of that Expense, but not as a sure one

  @id:banks/suggestions/unsure-income
  Scenario Outline: Money back from a shop with a new name
    Given I have paid "Zalando" before, but never "Decathlon"
    When 80.00 PLN from <name> wait for a Review and BeSave takes them for an Income
    Then it has no Suggestion to accept with one tap

    Examples:
      | name             |
      | "ZALANDO POLSKA" |
      | "DECATHLON"      |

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

  @id:banks/suggestions/uses-what-was-bought
  Scenario: The name of a seller misleads
    Given a payment to "Allegro" whose Order has toilet paper from the new seller "Telefony Nowak"
    When I look at the Suggestion for "Telefony Nowak"
    Then it is "Sprzątanie", where toilet paper belongs, and not "Internet i telefon"

  @id:banks/suggestions/known-merchant-keeps-its-category
  Scenario: A known seller sells something else this time
    Given the Merchant "Telefony Nowak" with the Category "Zakupy spożywcze"
    When a payment to "Allegro" is imported, whose Order has a phone case from "Telefony Nowak"
    Then it is an Expense at "Telefony Nowak" in "Zakupy spożywcze"

  @id:banks/suggestions/shop-email
  Scenario: What a new shop sells
    Given a payment of 129.00 PLN to the new Merchant "ABC SP. Z O.O." and an email about boots for 129.00 PLN in my Gmail
    When I review "ABC SP. Z O.O."
    Then I see the boots, and BeSave suggests "Ubrania i obuwie"
    And another User sees the boots only after I kept them in the Order of the payment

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

  @id:banks/suggestions/downloads-without-wifi
  Scenario: Downloading the model over the mobile network
    Given my phone has no Wi-Fi
    When I choose to download the model
    Then BeSave says that this may cost me money, and has not downloaded anything yet
    And it downloads the model once I choose to do it anyway
