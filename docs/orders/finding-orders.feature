Feature: Finding Orders

  @id:orders/finding-orders/known-seller
  Scenario: A seller that I bought from before
    Given the Merchant "Zdrowa Spiżarnia" with the Category "Zakupy spożywcze"
    When a payment of 89.99 PLN to "Allegro" is imported, and my Gmail has its email with only that seller
    Then it is an Expense at "Zdrowa Spiżarnia" in "Zakupy spożywcze" without a Review
    And it shows what I bought

  @id:orders/finding-orders/new-seller
  Scenario: Several payments to the same new seller
    Given two payments to "Allegro" for Orders from the new seller "Zdrowa Spiżarnia"
    When I review "Zdrowa Spiżarnia"
    Then I see both payments and what I bought with each
    And with the Category "Zakupy spożywcze", both are Expenses at "Zdrowa Spiżarnia" in it

  @id:orders/finding-orders/several-sellers
  Scenario: A payment for several sellers
    Given a payment of 100.00 PLN to "Allegro", of which 60.00 PLN went to the new seller "Mydlarnia" and 40.00 PLN to "Zdrowa Spiżarnia" with the Category "Zakupy spożywcze"
    When I review "Mydlarnia" and pick the Category "Kosmetyki"
    Then the payment is one Expense, divided into 60.00 PLN at "Mydlarnia" in "Kosmetyki" and 40.00 PLN at "Zdrowa Spiżarnia" in "Zakupy spożywcze"

  @id:orders/finding-orders/two-new-sellers
  Scenario: A payment for two new sellers
    Given a payment to "Allegro" for the new sellers "Mydlarnia" and "Zdrowa Spiżarnia"
    When I review only "Mydlarnia"
    Then the payment is not counted yet
    And it still waits in the Review of "Zdrowa Spiżarnia"

  @id:orders/finding-orders/payment-notice
  Scenario Outline: A payment through a Payment Service
    Given a payment of 45.00 PLN to "PayU", and PayU's email of that day about 45.00 PLN for "Kino Muza"
    And "Kino Muza" is <known>
    When BeSave imports the payment
    Then <result>

    Examples:
      | known                                | result                                                  |
      | a Merchant in "Wyjścia"              | it is an Expense at "Kino Muza" in "Wyjścia"            |
      | new                                  | it waits in the Review of "Kino Muza"                   |

  @id:orders/finding-orders/notice-names-allegro
  Scenario: Allegro paid through a Payment Service
    Given a payment to "PayU", and emails of the same amount and day from PayU for "Allegro" and from Allegro for "Zdrowa Spiżarnia"
    When BeSave imports the payment
    Then its Order has "Zdrowa Spiżarnia" and what I bought there

  @id:orders/finding-orders/shop-email
  Scenario: The email of a new shop
    Given a payment of 129.00 PLN to "PayU", PayU's email that names the new Merchant "ABC SP. Z O.O.", and a shop's email about boots for 129.00 PLN
    When I open the payment in the Review of "ABC SP. Z O.O."
    Then I can read the shop's email
    And another User sees "ABC SP. Z O.O.", but not the shop's email

  @id:orders/finding-orders/names-only-the-item
  Scenario: Something bought on OLX
    Given a payment to "PayU", and PayU's email that names "OLX" and "Rower dziecięcy"
    When I look at what waits for a Review
    Then the payment has to be decided by itself
    And its Review shows "Rower dziecięcy"

  @id:orders/finding-orders/delivery-and-discount
  Scenario: Delivery and a discount
    Given an Order with products for 60.00 PLN and delivery for 10.00 PLN from one seller, and products for 30.00 PLN from another
    When it is matched to its payment of 90.00 PLN, because a coupon took off 10.00 PLN
    Then the Parts are 63.00 PLN and 27.00 PLN

  @id:orders/finding-orders/ambiguous
  Scenario: Two emails about the same amount
    Given two payments of 50.00 PLN to "Allegro" on the same day, and two emails about 50.00 PLN, both from known sellers
    When BeSave imports the payments
    Then both wait for a Review, where I pick the right email
    And the email that I picked is no longer offered for the other payment

  @id:orders/finding-orders/nameless-payment
  Scenario: A payment without a name
    Given a payment of 89.99 PLN without a name and an email from Allegro about 89.99 PLN of the same day
    When I open the Review of the payment
    Then I am asked whether it was for that email's Order
    And if I agree, the seller is its Merchant

  @id:orders/finding-orders/not-from-allegro
  Scenario: An email that only claims to be from Allegro
    Given a payment to "Allegro", and an email of the same amount whose sender Gmail cannot confirm
    When BeSave imports the payment
    Then it waits for a Review without an Order

  @id:orders/finding-orders/refund-notice
  Scenario: PayU sends money back
    Given two Expenses at "Zalando" of 200.00 PLN, from 3 and 5 May, both paid through PayU
    And 80.00 PLN from "PayU" that waits for a Review
    When BeSave finds PayU's email about 80.00 PLN back from a payment of 200.00 PLN on 5 May
    Then the Review suggests a Refund of the Expense from 5 May, also to another User
    And nothing is saved until I agree

  @id:orders/finding-orders/another-user-sees-it
  Scenario: Another User's payment
    Given another User imported a payment to "Allegro", and its email is in my Gmail
    When BeSave opens on my phone and our phones sync
    Then the other User sees the Order too

  @id:orders/finding-orders/each-users-mailbox
  Scenario: Each of us pays through PayU
    Given another User and I have each connected our own Gmail
    And a payment of 45.00 PLN to "PayU" by me and one of 70.00 PLN by them, each with PayU's email in our own mailbox
    When both of us have opened BeSave and our phones have synced
    Then both payments have their Orders

  @id:orders/finding-orders/emails-in-two-mailboxes
  Scenario: I pay for what another User bought on Allegro
    Given a payment to "PayU", whose email that names "Allegro" is in my Gmail
    And Allegro's email of the same amount and day is in another User's Gmail
    When both of us have opened BeSave and our phones have synced
    Then the payment has an Order with its seller and what was bought

  @id:orders/finding-orders/permission-ended
  Scenario: Google ended the permission
    Given the permission to read Gmail ended two days ago
    When I open BeSave
    Then my banks are imported as usual
    And BeSave asks me to allow Gmail again
    And after that it finds the Orders of those two days

  @id:orders/finding-orders/unreadable-email
  Scenario: An email that BeSave does not understand
    Given Allegro changed how its emails look
    When BeSave reads a new one
    Then I am told that an email could not be read
    And its payment waits for a Review as before

  @id:orders/finding-orders/disconnects
  Scenario: Disconnecting Gmail
    Given Orders that were found in my Gmail
    When I disconnect it
    Then BeSave no longer reads my mail
    And another User's Gmail stays connected
    And the Orders are still in the Ledger
