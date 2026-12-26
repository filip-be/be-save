Feature: App lock

  @id:access/app-lock/locked-when-started
  Scenario: The app is locked when it starts
    Given I am signed in
    When I start the app
    Then I am asked for my fingerprint, face or PIN
    And I see nothing from the Ledger until I pass

  @id:access/app-lock/depends-on-time-out-of-sight
  Scenario Outline: Coming back to the app
    Given I unlocked the app and then switched to another one
    When I come back after <time>
    Then the app is <state>

    Examples:
      | time                 | state    |
      | 4 minutes 59 seconds | unlocked |
      | 5 minutes            | locked   |

  @id:access/app-lock/stays-locked-when-check-fails
  Scenario: The app stays locked when the check fails
    Given the app is locked
    When I cancel or fail the check
    Then the app stays locked
    And I can try again

  @id:access/app-lock/needs-a-screen-lock
  Scenario: A phone without a screen lock
    Given my phone has no screen lock
    When I start the app
    Then I am asked to set up a screen lock
    And I see nothing from the Ledger
