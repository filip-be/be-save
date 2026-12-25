Feature: Sign-in

  # Manual: tests cannot sign in to real Google accounts without storing their credentials.
  @manual @id:access/sign-in/member-signs-in-with-google
  Scenario: A Member signs in with Google
    Given I am a Member
    When I sign in with my Google account
    Then I see the Ledger
    And I was not asked for Microsoft Authenticator
    And I am still signed in when I open the app the next day

  # Manual: only Azure itself can prove that it refuses a stranger.
  @manual @id:access/sign-in/stranger-is-refused
  Scenario: A stranger is refused
    Given a Google account that does not belong to a Member
    When someone signs in with it
    Then they are told that they have no access
    And they see nothing from the Ledger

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
