Feature: Language and theme

  @id:settings/language-and-theme/follows-the-phone-at-first
  Scenario: BeSave follows the phone until I choose
    Given I have never changed the settings
    When I open the settings
    Then the language and the theme are both the same as on my phone

  @id:settings/language-and-theme/switches-language
  Scenario Outline: Choosing a language
    When I choose <choice> as the language
    Then BeSave is in <language>

    Examples:
      | choice        | language            |
      | English       | English             |
      | Polish        | Polish              |
      | same as phone | my phone's language |

  @id:settings/language-and-theme/switches-theme
  Scenario Outline: Choosing a theme
    When I choose <choice> as the theme
    Then BeSave is <look>

    Examples:
      | choice        | look                              |
      | light         | light                             |
      | dark          | dark                              |
      | same as phone | light or dark, as my phone is now |

  @id:settings/language-and-theme/remembers-the-choices
  Scenario: The choices are remembered
    Given I chose Polish and the dark theme
    When I open the app again
    Then BeSave is still in Polish and dark
