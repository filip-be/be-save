Feature: Missing names

  @id:banks/missing-names/gets-names
  Scenario: Asking the bank who was paid
    Given two payments of November and one of December that were imported without a name
    And the last payment to "Orlen" was an Expense in "Paliwo"
    When I get the missing names of November, and they are "Orlen" and "Kino Muza"
    Then the payment to "Orlen" is an Expense in "Paliwo"
    And the one to "Kino Muza" waits for a Review under that name
    And the one of December still has no name

  @id:banks/missing-names/goes-on-after-an-interruption
  Scenario: The connection breaks in between
    Given I am getting two missing names and the connection breaks after the first
    Then the first name is saved
    And another tap gets only the second one

  @id:banks/missing-names/new-login-helps
  Scenario: The bank wants a new login first
    Given the bank refuses to tell the missing names of November
    When I log in to it again, as BeSave offers
    Then BeSave gets the names of November

  @id:banks/missing-names/bank-never-tells
  Scenario: The bank does not tell names at all
    Given the bank refused, and refuses again after a new login
    Then I am told that these names stay missing
    And BeSave does not offer to get them any more

  @id:banks/missing-names/login-is-too-old
  Scenario: The new login is some hours old already
    Given the bank refused, and I logged in to it again
    When I ask for the names of an old month hours later, and the bank refuses again
    Then BeSave offers another login
    And after it, BeSave gets the names of that month

  @id:banks/missing-names/bank-does-not-know
  Scenario: The bank does not know who was paid either
    Given I asked for the missing name of a payment, and the bank does not know it
    When BeSave imports from the bank again
    Then the payment still waits without a name
    And BeSave does not offer to get its name any more

  @id:banks/missing-names/one-not-found
  Scenario: The bank cannot find one of the payments
    Given two payments without a name, and the bank cannot find one of them when asked
    When I log in to it again, as BeSave offers
    Then BeSave gets the name of the other
    And it still offers to get the names of other months

  @id:banks/missing-names/decision-counts-more
  Scenario: Another User has decided meanwhile
    Given another User decided about a payment without a name
    When I get its name without having synced, and then our phones sync
    Then the other User's decision counts
