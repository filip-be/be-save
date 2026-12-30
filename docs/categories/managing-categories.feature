Feature: Managing categories

  @id:categories/managing-categories/starts-with-a-ready-list
  Scenario: A new Ledger has starter Categories available
    Given a new Ledger
    When several Users sign in for the first time
    Then each of them sees the starter Categories
    And each Category appears once

  @id:categories/managing-categories/adds-a-category
  Scenario: Adding a Category to a new group
    When I add the Category Group "Zwierzęta" with the Category "Weterynarz"
    Then I can pick "Weterynarz" for an Expense

  @id:categories/managing-categories/renaming-changes-past-transactions
  Scenario: Renaming a Category also renames it in the past
    Given an Expense from last month in "Wyjścia"
    When I rename "Wyjścia" to "Kino i koncerty"
    Then last month's Overview shows the Expense under "Kino i koncerty"

  @id:categories/managing-categories/moving-changes-past-totals
  Scenario: Moving a Category also moves its past Transactions
    Given an Expense of 100.00 PLN from last month in "Rozrywka > Wakacje i podróże"
    When I move "Wakacje i podróże" to the Category Group "Transport"
    Then last month's Overview counts the 100.00 PLN in "Transport"

  @id:categories/managing-categories/retired-category-keeps-its-past
  Scenario: Retiring a Category keeps its past Transactions
    Given an Expense in "Bilety"
    When I retire "Bilety"
    Then I cannot pick "Bilety" for a new Expense
    And the Expense is still in "Bilety"

  @id:categories/managing-categories/brings-back-a-retired-category
  Scenario: Bringing back a Retired Category
    Given the Retired Category "Bilety"
    When I bring it back
    Then I can pick "Bilety" for an Expense

  @id:categories/managing-categories/refuses-empty-and-taken-names
  Scenario Outline: A Category needs a name that is not taken yet
    Given the Category Group "Transport" with the Category "Paliwo"
    When I add the Category "<name>" to "Transport"
    Then I am told that <reason>
    And the Category is not added

    Examples:
      | name   | reason                             |
      |        | a Category needs a name            |
      | Paliwo | "Transport" already has "Paliwo"   |
      | paliwo | "Transport" already has "Paliwo"   |

  @id:categories/managing-categories/income-stays-apart
  Scenario Outline: Categories do not move between Income and Expenses
    When I move "<category>" to another Category Group
    Then I am not offered "<group>"

    Examples:
      | category      | group     |
      | Paliwo        | Przychody |
      | Wynagrodzenie | Transport |

  @id:categories/managing-categories/adds-while-picking
  Scenario Outline: The right Category is missing while I <do something>
    Given I <do something> and have filled in an amount
    When I add the Category "<category>" to "<group>" from the list of Categories
    Then I am back where I was, with the amount and the new Category picked
    And the Category stays even if I leave without saving

    Examples:
      | do something                 | category   | group     |
      | add an Expense               | Rower      | Transport |
      | edit an Expense              | Rower      | Transport |
      | add an Income                | Premia     | Przychody |
      | review a Bank Transaction    | Kino       | Rozrywka  |

  @id:categories/managing-categories/says-what-belongs
  Scenario: Saying what belongs in a Category
    Given I add the Category "Kot"
    When BeSave offers kinds of shops for it and I tap "sklepy zoologiczne" and add "żwirek"
    Then the Category says "sklepy zoologiczne, żwirek"
    And I can change that later

  @id:categories/managing-categories/drafts-what-belongs
  Scenario: Drafting what belongs in a Category
    Given my phone can write text by itself, and another User's phone cannot
    When I add the Category "Kot", let BeSave draft what belongs in it, change the draft and save
    Then the other User sees the text as I saved it
    And they can change it, but are not offered a draft
