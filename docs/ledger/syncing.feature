Feature: Syncing

  @id:ledger/syncing/offline-change-reaches-other-users
  Scenario: A change made offline reaches other Users
    Given my phone has no connection
    And I add an Expense
    And I see that it is waiting to sync
    When the connection returns while the app is open
    Then another User sees the Expense after their next sync

  @id:ledger/syncing/new-phone-gets-the-whole-ledger
  Scenario: A new phone gets the whole Ledger
    Given a Ledger with two years of Transactions
    When I sign in on a new phone
    Then I see all of them

  @id:ledger/syncing/keeps-additions-from-everyone
  Scenario: Users add Transactions at the same time
    Given another User and I are offline
    And each of us adds an Expense
    When our phones sync at the same moment
    Then each of us sees both Expenses

  @id:ledger/syncing/latest-edit-wins
  Scenario: The latest edit of the same Transaction wins
    Given an Expense of 50.00 PLN that another User and I both see
    And the other User changes it to 60.00 PLN while offline
    And I later change its date while offline
    When our phones sync, in any order
    Then each of us sees my version, with 50.00 PLN and the new date
    And the Expense appears once

  @id:ledger/syncing/deleting-counts-as-an-edit
  Scenario Outline: One User deletes what another edits
    Given an Expense that another User and I both see
    And while we are offline, one of us <first> it and later the other <second> it
    When our phones sync, in any order
    Then the Expense is <result> on each phone

    Examples:
      | first   | second  | result  |
      | edits   | deletes | gone    |
      | deletes | edits   | present |

  @id:ledger/syncing/failed-sync-loses-nothing
  Scenario: A failed sync loses nothing
    Given an Expense that is waiting to sync
    When the sync fails and I close the app
    Then the Expense is still there when I open the app again
    And it syncs once a sync succeeds

  @id:ledger/syncing/outdated-app-asks-for-update
  Scenario: An outdated app does not touch a newer Ledger
    Given another User's newer app has changed the Ledger's format
    When my older app syncs
    Then I am asked to update the app
    And the shared Ledger is unchanged
    And my own changes are still on my phone
