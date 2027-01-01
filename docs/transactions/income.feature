Feature: Income

  @id:transactions/income/adds-an-income
  Scenario: Adding an Income
    When I add an Income of 5000.00 PLN in "Wynagrodzenie" with the Payer "Pracodawca"
    Then it is in the Ledger with today's date
    And it shows that I added it

  @id:transactions/income/offers-only-matching-categories
  Scenario Outline: Only fitting Categories are offered
    When I add <transaction>
    Then I can pick "<offered>" but not "<missing>"

    Examples:
      | transaction | offered       | missing       |
      | an Income   | Wynagrodzenie | Paliwo        |
      | an Expense  | Paliwo        | Wynagrodzenie |

  @id:transactions/income/edits-and-deletes
  Scenario: Correcting an Income
    Given an Income of 5000.00 PLN that another User added
    When I change it to 5200.00 PLN
    Then its History shows both amounts
    And when I delete it, it is gone from the Ledger and from every Overview

  @id:transactions/income/refuses-wrong-input
  Scenario Outline: What cannot be right is refused
    When I add an Income <mistake>
    Then I am told that <reason>
    And nothing is saved

    Examples:
      | mistake            | reason                              |
      | of 0 PLN           | the amount must be above zero       |
      | of 1.234 PLN       | an amount has at most two decimals  |
      | dated tomorrow     | the date cannot be in the future    |
      | without a Category | an Income needs a Category          |

  @id:transactions/income/needs-a-payer
  Scenario Outline: An Income without a Payer is not saved
    Given <an Income without one>
    When I save it without picking a Payer
    Then I am told to pick one
    And nothing is saved

    Examples:
      | an Income without one                                  |
      | a new Income with an amount and a Category             |
      | an Income from before, which has no Payer, that I edit |
      | money without a name that waits for a Review           |

  @id:transactions/income/takes-the-payers-category
  Scenario Outline: The Category of a picked Payer
    Given the last Income from "Pracodawca" was in "Wynagrodzenie"
    When I add an Income, <pick a Category or not> and pick "Pracodawca"
    Then the form has the Category <category>

    Examples:
      | pick a Category or not | category         |
      | pick no Category       | "Wynagrodzenie"  |
      | pick "Inne przychody"  | "Inne przychody" |

  @id:transactions/income/lists-each-payer-once
  Scenario: Each Payer is listed once, the most used first
    Given an Income from "Praca dorywcza", two from "Pracodawca" and one from "pracodawca"
    When I search for "prac" among the Payers for a new Income
    Then "Pracodawca" is first, and "Praca dorywcza" second
