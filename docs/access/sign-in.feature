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
