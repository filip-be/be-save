Feature: Bank accounts

  # Manual: tests cannot log in to a real bank.
  @manual @id:banks/bank-accounts/imports-from-a-real-bank
  Scenario: Connecting a real bank
    Given I have an account at one of the supported banks
    When I connect it and log in on the bank's page
    Then its Bank Transactions since the Starting Date are in BeSave, each of them once

  @id:banks/bank-accounts/copies-what-to-register
  Scenario: Filling in the registration form
    Given I am registering with Enable Banking
    When I copy what BeSave shows for a field of its form
    Then I can paste exactly that into the form

  @id:banks/bank-accounts/connects-chosen-accounts
  Scenario: Choosing what to import from
    Given my bank has the accounts "Konto osobiste" and "Konto wakacyjne"
    When I connect the bank and choose only "Konto osobiste", named "Codzienne"
    Then "Codzienne" is among the Bank Accounts
    And nothing is imported from "Konto wakacyjne"

  @id:banks/bank-accounts/asks-once-for-the-starting-date
  Scenario: One Starting Date for everyone
    Given nobody has imported anything yet
    When I choose my first Bank Account
    Then I am asked for the Starting Date, which begins as the first day of this year
    And nobody is asked again, whichever Bank Account they add

  @id:banks/bank-accounts/changes-the-starting-date
  Scenario Outline: Changing the Starting Date
    Given the Starting Date is 1 March, and what was booked since then is imported
    When another User changes it to <day>
    Then after the next import, the Ledger has everything since <since>

    Examples:
      | day        | since      |
      | 1 February | 1 February |
      | 1 April    | 1 March    |

  @id:banks/bank-accounts/separates-currencies
  Scenario: An account in several currencies
    Given my bank lists one account once in PLN and once in EUR
    When I connect both, named "Revolut PLN" and "Revolut EUR"
    Then they are two Bank Accounts
    And each payment appears once, in the one with its currency

  @id:banks/bank-accounts/refused-login-connects-nothing
  Scenario: Cancelling at the bank
    When I cancel the login on the bank's page
    Then I am told that the bank was not connected
    And I can try again

  @id:banks/bank-accounts/unlinked-accounts-connect-nothing
  Scenario: Forgetting to link accounts at Enable Banking
    Given none of my accounts at a bank is linked to my application at Enable Banking
    When I log in to the bank
    Then I am told to link the accounts first
    And no Bank Connection is added, and one that I had before stays

  @id:banks/bank-accounts/renames-an-account
  Scenario: Renaming a Bank Account
    Given another User connected the Bank Account "Codzienne"
    When I rename it to "Wspólne"
    Then everything imported from it shows "Wspólne"

  @id:banks/bank-accounts/pauses-imports
  Scenario: Pausing imports
    Given I paused the Bank Account "Codzienne"
    When BeSave imports
    Then nothing new comes from "Codzienne"
    And what was missed is imported once I turn it on again

  @id:banks/bank-accounts/shared-account-appears-once
  Scenario: Two Users connect the same shared account
    Given another User connected our shared account and named it "Dom"
    When I connect the same account
    Then there is one Bank Account, still named "Dom"
    And each of its Bank Transactions appears once

  @id:banks/bank-accounts/asks-to-renew
  Scenario Outline: A Bank Connection has to be renewed
    Given my Bank Connection <state>
    When I open the app
    Then I am asked to log in to the bank again
    And after I do, imports continue under the same name

    Examples:
      | state              |
      | ends in five days  |
      | has ended          |

  @id:banks/bank-accounts/renewal-returns-only-some
  Scenario Outline: The bank returns only some of the accounts
    Given BeSave imports from "Codzienne" and "Wakacje" at one bank
    When I renew the Bank Connection and the bank returns only "Codzienne"
    Then I am told that "Wakacje" is missing
    And the reminder ends once I <way out>

    Examples:
      | way out                                      |
      | pause "Wakacje"                              |
      | log in again and the bank returns "Wakacje"  |

  @id:banks/bank-accounts/renews-under-a-new-name
  Scenario: The bank has a new name
    Given a connected bank that is now listed under another name
    When I renew its Bank Connection
    Then I am asked to pick the bank again
    And after I log in, imports continue under the same name and from where they were

  @id:banks/bank-accounts/signing-out-ends-connections
  Scenario: Signing out ends the phone's Bank Connections
    Given I connected a bank
    When I sign out
    Then BeSave can no longer import from it until I connect it again
    And the other Users still see what was imported
