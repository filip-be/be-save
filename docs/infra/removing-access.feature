Feature: Removing access

  # Manual: only Azure itself can prove that it refuses a removed User.
  @manual @id:infra/removing-access/removed-user-is-refused
  Scenario: A removed User is refused
    Given a User who is signed in
    When I remove their access as the Administrator
    Then their app can no longer reach the remote files

  # Manual: only Azure itself can prove that it refuses the lost phone.
  @manual @id:infra/removing-access/lost-phone-stays-out
  Scenario: A lost phone stays out
    Given a User who lost their phone
    When I give them a new account as the Administrator
    Then they can sign in on another phone
    And the lost phone still cannot reach the remote files
