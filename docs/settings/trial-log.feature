Feature: Trial log

  @id:settings/trial-log/off-by-default
  Scenario: Nothing is recorded until I ask for it
    Given I have never switched on the trial log
    When I accept a Suggestion
    Then there is no log
    And the settings offer to record one

  @id:settings/trial-log/records-decisions
  Scenario Outline: What I save is compared with what BeSave suggested
    Given the trial log is on
    And BeSave suggests an Expense, most likely in Prezenty, then Hobby and then Leki
    When I save <what>
    Then the log has the three Categories with their probabilities, and how many payments it was about
    And it says that my answer was <answer>

    Examples:
      | what                       | answer               |
      | the Suggestion with a tap  | the same             |
      | several at once            | the same             |
      | Hobby                      | the second Category  |
      | Leki                       | the third Category   |
      | Ubrania i obuwie           | another Category     |
      | a Category that I just add | another Category     |
      | an Own Transfer            | another kind         |
      | only one of its payments   | for one payment only |

  @id:settings/trial-log/says-why-not-sure
  Scenario: The log says what kept a Suggestion from being sure
    Given the trial log is on
    And BeSave is not sure about "ZABKA POLSKA", because it may be the known Merchant Żabka
    When I decide about it
    Then the log says that the name was in doubt

  @id:settings/trial-log/records-corrections
  Scenario: The log knows what I correct later
    Given the trial log is on
    And I accepted that payments to Kiosk are for Prezenty
    And BeSave put the next one there by itself
    When I move all of them to Hobby
    Then the log says how many payments I moved from where to where
    And that I had decided two of them, and BeSave one

  @id:settings/trial-log/records-how-long
  Scenario: The log says how long everything takes
    Given the trial log is on
    When BeSave syncs, imports, looks for Orders and asks the model
    Then the log says when each of them began, and how long it took
    And how long each question to the model took

  @id:settings/trial-log/records-connections
  Scenario Outline: The log says why something did not work
    Given the trial log is on
    When <what happens>
    Then the log says <what>, without anything else from the answer

    Examples:
      | what happens                            | what                              |
      | a bank refuses                          | its code                          |
      | a Bank Connection has ended             | that it is over                   |
      | a login at a bank fails                 | that the bank had an error        |
      | Google cannot be reached                | that there was no connection      |
      | Google has ended the permission         | that it ended                     |
      | a sync fails                            | the code of the answer            |
      | the model is to be downloaded, no Wi-Fi | that there was none               |

  @id:settings/trial-log/records-emails
  Scenario: The log says what the emails about a payment gave
    Given the trial log is on
    When BeSave looks for Orders in my Gmail
    Then the log says for each payment how many emails it found, read and did not understand
    And whether it found the seller, was in doubt or found none

  @id:settings/trial-log/tells-what-was-unfinished
  Scenario: The log survives when Android ends the app
    Given the trial log is on
    And BeSave is syncing
    When Android ends the app because the memory is low
    And I open it again
    Then the log shows that the sync began and never ended
    And that Android ended the app because the memory was low
    And it goes on recording

  @id:settings/trial-log/says-nothing-personal
  Scenario: The log holds nothing personal
    Given the trial log is on
    When I connect a bank and Gmail, import, decide, add a Category, correct something and run into errors
    Then the log has no name, amount, account number, text of a bank or an email, or key

  @id:settings/trial-log/shares-only-when-asked
  Scenario: I read the log and share it
    Given the trial log is on
    When I tap "Read it first" and then "Share the log"
    Then Android offers apps that can open the text file, and then apps that I can send it to
    And BeSave has sent it nowhere by itself

  @id:settings/trial-log/deletes-it
  Scenario Outline: The log is deleted
    Given I recorded a trial log
    When I <end it>
    Then the log is gone from the phone

    Examples:
      | end it        |
      | switch it off |
      | sign out      |

  @id:settings/trial-log/never-disturbs
  Scenario Outline: The log never gets in my way
    Given the trial log is on
    And <trouble>
    When I accept a Suggestion
    Then it is saved as always

    Examples:
      | trouble                       |
      | the log cannot be written     |
      | the log is as long as it gets |
