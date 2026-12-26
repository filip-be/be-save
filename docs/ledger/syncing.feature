Feature: Syncing

  @id:ledger/syncing/offline-change-syncs-when-connection-returns
  Scenario: An Expense added offline syncs when the connection returns
    Given my phone has no connection
    And I added an Expense that is waiting to sync
    When the connection returns while the app is open
    Then the Expense is synced

  @id:ledger/syncing/shows-changes-from-other-users
  Scenario: A sync brings in what other Users added
    Given another User added an Expense and it is synced
    When my app syncs
    Then I see the Expense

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
  Scenario: An outdated app asks for an update instead of syncing
    Given another User has a newer version of the app
    And it saves details in the Ledger that my version does not know
    When my app syncs
    Then I am asked to update the app
    And the other User's details are not lost
    And my own changes wait on my phone until I update
