Feature: Sign-in

  # Manual: tests cannot sign in to real Google accounts without storing their credentials.
  @manual @id:access/sign-in/user-signs-in-with-google
  Scenario: A User signs in with Google
    Given I am a User
    When I sign in with my Google account
    Then I see the Ledger
    And I am not asked for Microsoft Authenticator

  # Manual: only Azure itself can prove that it refuses a stranger.
  @manual @id:access/sign-in/stranger-is-refused
  Scenario: A stranger is refused
    Given I am not a User
    When I try to sign in with my Google account
    Then I am told that I have no access
    And I see nothing from the Ledger

  # Manual: Microsoft decides how long a sign-in lasts, so only a real one proves it.
  @manual @id:access/sign-in/stays-signed-in
  Scenario: A User stays signed in
    Given I signed in yesterday
    When I open the app
    Then the Ledger syncs without asking me to sign in again

  @id:access/sign-in/expired-sign-in-keeps-ledger-usable
  Scenario: The Ledger stays usable when the sign-in expires
    Given my sign-in has expired
    When I add an Expense
    Then the Expense is saved on my phone
    And I am asked to sign in again so that it can sync

  @id:access/sign-in/signing-out-removes-ledger
  Scenario: Signing out removes the Ledger from the phone
    Given all my changes have synced
    When I sign out
    Then the Ledger is no longer on my phone

  @id:access/sign-in/signing-out-warns-about-unsynced-changes
  Scenario: Signing out warns about changes that have not synced
    Given an Expense that has not synced yet
    When I sign out
    Then I am warned that the Expense will be lost
    And I can cancel and stay signed in
