---
name: capabilities
description: How BeSave documents capabilities, features and Gherkin scenarios in docs/. Use when planning, adding, changing or removing any behaviour a user would notice, including during a grilling session, and whenever editing docs/, a .feature file or CONTEXT.md.
---

# Capabilities, features and scenarios

```
CONTEXT.md                 glossary of domain terms
docs/<capability>/
  README.md                what the capability is for, with links to its features
  <feature>.md             feature description
  <feature>.feature        scenarios
  <feature>[-<what>].png   screenshots, if the feature has a screen
```

A capability is something the system does for its user. A feature is one slice of it. Names are kebab-case, and the code module uses the capability's name.

Describe only behaviour that exists or is built in the same pull request.

## Feature description

```md
# Allegro sync

Who needs this and why.

## How it works

The behaviour in plain words.

## Rules

Business rules that hold in every case.

## Out of scope

What it deliberately does not do.

## References

- [Scenarios](allegro-sync.feature)
- Code: link to the slice folder
```

Leave out sections with nothing to say. Add the code link when the code exists, and link to folders, because links to files and lines go stale. Explain rules here and put examples in the scenarios.

### Screenshots

If the feature has a screen, show it at the end of "How it works", so that people and agents see what it looks like. One to three typical examples are enough. Never try to show every case.

```md
<img src="allegro-sync.png" width="260" alt="Purchases found in Allegro, ready to import">
```

- Say in `alt` what the screenshot shows.
- Draw them with the test described in the root `README.md`, never by hand, and only with made-up data.
- Skip them while planning, because the screen does not exist yet. Add them once it is built, in the same pull request.

## Scenarios

```gherkin
Feature: Allegro sync

  @id:transactions/allegro-sync/skips-imported-purchases
  Scenario: Already imported purchases are skipped
    Given a purchase that was imported yesterday
    When I sync with Allegro
    Then the purchase appears once in my transactions
```

- Describe what the user wants and sees, not screens, endpoints or tables.
- Cover the main path and the edge cases that matter to the user. Leave technical edge cases to unit tests.
- Use English Gherkin keywords, which the check relies on.
- Every scenario has one id: `@id:<capability>/<feature>/<scenario-slug>`. If you rename any part, update the tests that reference it.
- When expected behaviour changes, change the scenario before the code. Never change a scenario just to match what the code does.

If automated tests cannot prove a scenario, tag it `@manual` and give the reason in a comment directly above its tags. This is exceptional, so ask the user first.

```gherkin
  # Manual: Allegro has no sandbox for expired consents.
  @manual @id:transactions/allegro-sync/asks-to-reconnect
  Scenario: Expired consent asks me to reconnect
```

## Glossary

When a domain term is settled, add it to the root `CONTEXT.md`. Give each term one or two sentences on what it is, plus the synonyms to avoid. Leave out implementation details.
