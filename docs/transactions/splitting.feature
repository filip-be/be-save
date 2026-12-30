Feature: Splitting

  @id:transactions/splitting/counts-in-each-category
  Scenario: One payment for two Categories
    Given an Expense of 100.00 PLN at "Allegro"
    When I divide it into 60.00 PLN in "Kosmetyki" and 40.00 PLN in "Zakupy spożywcze"
    Then the Transactions list it once with 100.00 PLN
    And the Overview counts 60.00 PLN in "Kosmetyki" and 40.00 PLN in "Zakupy spożywcze"

  @id:transactions/splitting/adds-up
  Scenario: The Parts do not add up
    Given I divide an Expense of 100.00 PLN and gave the first Part 60.00 PLN
    Then 40.00 PLN is offered for the next Part
    And I cannot save while the Parts add up to something else than 100.00 PLN

  @id:transactions/splitting/merchant-of-a-part
  Scenario Outline: The Merchant of a Part
    Given the Merchant "Mydlarnia" with the Category "Kosmetyki"
    When I divide an Expense at "Allegro" and <pick> for its second Part
    Then that Part is at <merchant>

    Examples:
      | pick                                                     | merchant    |
      | pick nothing                                             | "Allegro"   |
      | pick "Mydlarnia"                                         | "Mydlarnia" |
      | add "Kokos"                                              | "Kokos"     |
      | pick "Mydlarnia", and then the same as the whole Expense | "Allegro"   |

  @id:transactions/splitting/category-of-a-part
  Scenario Outline: The Category that a Part begins with
    Given the Merchants "Lidl" with the Category "Zakupy spożywcze" and "Mydlarnia" with "Kosmetyki"
    When I divide a new Expense at "Lidl" and <pick> for its first Part
    Then that Part has the Category <category>, as long as I pick none

    Examples:
      | pick             | category           |
      | pick nothing     | "Zakupy spożywcze" |
      | pick "Mydlarnia" | "Kosmetyki"        |

  @id:transactions/splitting/during-a-review
  Scenario: Dividing a payment that waits for a Review
    Given a payment of 100.00 PLN to "Allegro" waits for a Review
    When I divide it into two Parts and save
    Then it is one divided Expense, marked with its Bank Account

  @id:transactions/splitting/only-this-payment
  Scenario: Dividing one of several payments to a new Merchant
    Given three payments to the new Merchant "Lidl" wait for a Review
    When I open one of them and divide it into "Zakupy spożywcze" and "Ubrania i obuwie"
    Then the other two still wait for the Review of "Lidl"

  @id:transactions/splitting/corrects-a-part
  Scenario Outline: A Part of a known Merchant gets another Category
    Given the Merchant "Mydlarnia" with the Category "Kosmetyki", and an Expense with a Part at "Mydlarnia"
    When I give that Part the Category "Prezenty" and say <answer>
    Then the next payment to "Mydlarnia" becomes an Expense in <category>

    Examples:
      | answer        | category    |
      | only this one | "Kosmetyki" |
      | from now on   | "Prezenty"  |

  @id:transactions/splitting/refund-of-a-part
  Scenario: Money back for one Part
    Given an Expense divided into 60.00 PLN in "Kosmetyki" and 40.00 PLN in "Zakupy spożywcze"
    When I add a Refund of 40.00 PLN
    Then the Part in "Zakupy spożywcze" is suggested for it
    And with that Part, the Overview counts nothing in "Zakupy spożywcze" and 60.00 PLN in "Kosmetyki"

  @id:transactions/splitting/refund-of-the-whole
  Scenario Outline: Money back for the whole Expense
    Given an Expense divided into 60.00 PLN in "Kosmetyki" and 40.00 PLN in "Zakupy spożywcze"
    When I add a Refund of <amount> PLN for the whole Expense
    Then the Overview counts <cosmetics> PLN in "Kosmetyki" and <food> PLN in "Zakupy spożywcze"

    Examples:
      | amount | cosmetics | food  |
      | 100.00 | 0.00      | 0.00  |
      | 50.00  | 30.00     | 20.00 |

  @id:transactions/splitting/keeps-refunded-parts
  Scenario: A Part with a Refund
    Given a Part of 40.00 PLN with a Refund of 30.00 PLN
    Then I can neither remove it nor make it smaller than 30.00 PLN

  @id:transactions/splitting/joins-again
  Scenario: Joining the Parts
    Given a divided Expense without Refunds
    When I join its Parts and pick the Category "Inne"
    Then all of it is counted in "Inne"

  @id:transactions/splitting/part-is-gone
  Scenario: A Refund whose Part another User removed
    Given another User and I are offline with the same divided Expense
    And I add a Refund to a Part, and they join the Parts of the Expense
    When our phones sync
    Then the Refund is still subtracted from the Expense
