Feature: Restoring files

  # Manual: the old versions are kept by Azure, so only Azure proves that they come back.
  @manual @id:infra/restoring-files/earlier-version-comes-back
  Scenario: An earlier version of a file comes back
    Given a file that was damaged yesterday
    And all Users have signed out
    When I restore the version from before the damage as the Administrator
    Then all Users see its content after they sign in again
