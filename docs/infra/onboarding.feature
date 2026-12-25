Feature: Onboarding

  # Manual: it needs new Azure and Google accounts and real phones.
  @manual @id:infra/onboarding/users-can-start
  Scenario: Users can start after the onboarding
    Given I am the Administrator and nothing is set up yet
    When I follow the onboarding
    Then the invited Users can install the app and sign in
