Feature: Removing access

  # Manual: only Azure itself can prove that it refuses a removed User.
  @manual @id:infra/removing-access/removed-user-is-refused
  Scenario: A removed User is refused
    Given a User who is signed in
    When I remove their access as the Administrator
    Then their app can no longer reach the remote files
