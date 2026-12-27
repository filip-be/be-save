Feature: Allegro

  @id:orders/allegro/one-seller
  Scenario: A payment for one seller's items
    Given a payment of 89.99 PLN to "Allegro" waits for a Review
    When BeSave finds an email about an Order of 89.99 PLN from the same day
    Then the Review shows its items and the seller as the Merchant
    And BeSave suggests a Category from the items

  @id:orders/allegro/several-sellers
  Scenario: A payment for several sellers
    Given a payment of 100.00 PLN to "Allegro" waits for a Review
    And its Order has toilet paper for 60.00 PLN from one seller and coconut milk for 40.00 PLN from another
    When I open the Review
    Then it is divided into 60.00 PLN and 40.00 PLN, each with its seller, its items and a suggested Category

  @id:orders/allegro/known-seller
  Scenario: A seller that I bought from before
    Given I put a Part of an earlier Order from the seller "zdrowa-spizarnia" in "Zakupy spożywcze"
    When the next Order from "zdrowa-spizarnia" is matched to a payment
    Then its Part has the Category "Zakupy spożywcze"

  @id:orders/allegro/delivery-and-discount
  Scenario: Delivery and a discount
    Given an Order with 60.00 PLN and 30.00 PLN from two sellers, 10.00 PLN for the first one's delivery and a discount of 10.00 PLN
    When it is matched to its payment of 90.00 PLN
    Then the Parts are 63.00 PLN and 27.00 PLN

  @id:orders/allegro/ambiguous
  Scenario: Two Orders of the same amount
    Given two Orders of 50.00 PLN and one payment of 50.00 PLN on the same day
    When I open the Review of the payment
    Then I pick which of the two Orders it was
    And only the other one is offered for the next payment of 50.00 PLN

  @id:orders/allegro/nameless-payment
  Scenario Outline: A payment that does not say Allegro
    Given a payment of 89.99 PLN <to whom> and an Order of 89.99 PLN from the same day
    When I open the Review of the payment
    Then I am asked whether it was for that Order

    Examples:
      | to whom        |
      | without a name |
      | to "PayU"      |

  @id:orders/allegro/late-email
  Scenario: An Order found after the Review
    Given I already decided a payment to "Allegro"
    When BeSave finds its Order
    Then the Expense still has the Category I picked
    And it offers to add what was bought

  @id:orders/allegro/permission-ended
  Scenario: Google ended the permission
    Given the permission to read Gmail ended two days ago
    When I open BeSave
    Then my banks are imported as usual
    And BeSave asks me to allow Gmail again
    And after that it finds the Orders of those two days

  @id:orders/allegro/unreadable-email
  Scenario: An email that BeSave does not understand
    Given Allegro changed how its emails look
    When BeSave reads a new one
    Then I am told that an Order could not be read
    And its payment waits for a Review as before

  @id:orders/allegro/disconnects
  Scenario: Disconnecting Gmail
    Given Orders that were found in my Gmail
    When I disconnect it
    Then BeSave no longer reads my mail
    And the Orders are still in the Ledger
