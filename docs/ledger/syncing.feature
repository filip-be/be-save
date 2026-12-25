Feature: Syncing

  @id:ledger/syncing/offline-change-reaches-the-other-member
  Scenario: A change made offline reaches the other Member
    Given my phone has no connection
    And I add an Expense
    And I see that it is waiting to sync
    When the connection returns while the app is open
    Then the other Member sees the Expense after their next sync

  @id:ledger/syncing/new-phone-gets-the-whole-ledger
  Scenario: A new phone gets the whole Ledger
    Given a Ledger with two years of Transactions
    When I sign in on a new phone
    Then I see all of them

  @id:ledger/syncing/keeps-additions-from-both
  Scenario: Both Members add Transactions at the same time
    Given both phones are offline
    And each Member adds an Expense
    When both phones sync at the same moment
    Then both Members see both Expenses

  @id:ledger/syncing/latest-edit-wins
  Scenario: The latest edit of the same Transaction wins
    Given an Expense of 50.00 PLN on both phones
    And the other Member changes it to 60.00 PLN while offline
    And I later change its date while offline
    When both phones sync, in any order
    Then both Members see my version, with 50.00 PLN and the new date
    And the Expense appears once

  @id:ledger/syncing/deleting-counts-as-an-edit
  Scenario Outline: One Member deletes what the other edits
    Given an Expense on both phones
    And while both are offline, one Member <first> it and later the other Member <second> it
    When both phones sync, in any order
    Then the Expense is <result> on both phones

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
    Given the other Member's newer app has changed the Ledger's format
    When my older app syncs
    Then I am asked to update the app
    And the shared Ledger is unchanged
    And my own changes are still on my phone
