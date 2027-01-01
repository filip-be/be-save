Feature: Managing merchants

  @id:merchants/managing-merchants/joins-a-similar-name
  Scenario: A new spelling of a known Merchant
    Given the Merchant "Żabka" with the Category "Zakupy spożywcze"
    And two payments to "ZABKA POLSKA" wait for a Review
    When I review "ZABKA POLSKA"
    Then I am asked whether it is "Żabka"
    And if I agree, I need not pick a Merchant or a Category
    And both are Expenses at "Żabka" in "Zakupy spożywcze"
    And the next payment to "ZABKA POLSKA" becomes one without a Review

  @id:merchants/managing-merchants/keeps-a-similar-name-apart
  Scenario: A similar name that is someone else
    Given the Merchant "Orlen" and a payment to "Orlen Paczka" that waits for a Review
    When I say that it is not "Orlen" and pick the Category "Inne"
    Then "Orlen Paczka" is a Merchant of its own
    And I am not asked about it again

  @id:merchants/managing-merchants/picks-someone-else
  Scenario Outline: A similar name that belongs to another Merchant
    Given the Merchants "Orlen" and "InPost" and a payment to "Orlen Paczka" that waits for a Review
    When I say that it is someone else and <pick or add> as its Merchant
    Then the payment and the next one to "Orlen Paczka" are Expenses at <merchant>

    Examples:
      | pick or add  | merchant |
      | pick "InPost" | "InPost" |
      | add "Paczki"  | "Paczki" |

  @id:merchants/managing-merchants/needs-an-answer
  Scenario: The question about a similar name has to be answered
    Given the Merchant "Orlen" and a payment to "Orlen Paczka" that waits for a Review
    When I pick the Category "Inne" and save it without saying whether it is "Orlen"
    Then I am told to pick a Merchant
    And the payment still waits for a Review

  @id:merchants/managing-merchants/once-or-from-now-on
  Scenario Outline: Another Category for a known Merchant
    Given the Merchant "Decathlon" with the Category "Hobby"
    When I move one of its Expenses to "Prezenty" and say <answer>
    Then the next payment to "Decathlon" becomes an Expense in <category>

    Examples:
      | answer          | category   |
      | only this one   | "Hobby"    |
      | from now on     | "Prezenty" |

  @id:merchants/managing-merchants/picks-another
  Scenario Outline: Another Merchant for an Expense
    Given a payment to "JAN KOWALSKI" became an Expense at the Merchant "JAN KOWALSKI"
    When I pick the Merchant "Warzywniak" for it and say <answer>
    Then the next payment to "JAN KOWALSKI" becomes an Expense at <merchant>

    Examples:
      | answer        | merchant       |
      | only this one | "JAN KOWALSKI" |
      | from now on   | "Warzywniak"   |

  @id:merchants/managing-merchants/same-new-name-offline
  Scenario: Two Users decide about the same new name while offline
    Given another User and I are offline, and a payment to "Kino Muza" waits for a Review on both phones
    When each of us decides about it and our phones sync
    Then there is one Merchant "Kino Muza", with the Category of the later decision
    And the payment is an Expense in that Category

  @id:merchants/managing-merchants/renames
  Scenario: Renaming a Merchant
    Given Expenses at the Merchant "JMP S.A. BIEDRONKA"
    When I rename it to "Biedronka"
    Then its past Expenses show "Biedronka"
    And its next payment is recognised as before

  @id:merchants/managing-merchants/joins-by-hand
  Scenario: Joining two Merchants
    Given the Merchants "Lidl" in "Zakupy spożywcze" and "LIDL SP. Z O.O." in "Inne"
    When I join the second one with "Lidl"
    Then the next payment to "LIDL SP. Z O.O." becomes an Expense at "Lidl" in "Zakupy spożywcze"
    And past Expenses keep their Categories

  @id:merchants/managing-merchants/takes-a-name-out
  Scenario: Undoing a wrong join
    Given the Merchant "Orlen" also has the name "ORLEN PACZKA"
    When I take that name out
    Then the next payment to "ORLEN PACZKA" waits for a Review

  @id:merchants/managing-merchants/always-asks
  Scenario: A Merchant whose name does not say what was bought
    Given I switched on "Always ask me" for the Merchant "Empik"
    When two payments to "Empik" are imported
    Then both wait for a Review
    And deciding one of them does not decide the other

  @id:merchants/managing-merchants/known-services-always-ask
  Scenario: Allegro asks from the start
    Given nobody has decided about a payment to "Allegro" yet
    When a payment to "Allegro" is imported
    Then it waits for a Review
    And the Merchant "Allegro" has "Always ask me" switched on

  @id:merchants/managing-merchants/joined-by-two-users
  Scenario: Two Users join different names while offline
    Given another User and I are offline
    And I join "ZABKA Z1" with "Żabka", and they join "ZABKA Z2" with it
    When our phones sync
    Then "Żabka" has both names

  @id:merchants/managing-merchants/older-expenses
  Scenario: A Merchant from before this feature
    Given an imported Expense at "Rossmann" in "Kosmetyki", decided before there were Merchants
    When a new payment to "Rossmann" is imported
    Then it becomes an Expense in "Kosmetyki" without a Review
