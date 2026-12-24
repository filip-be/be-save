# Scenarios define expected behaviour

## Context

What matters most is what the user wants and what a feature is expected to do. Unit tests describe this poorly, because they follow the shape of the code. Executing Gherkin directly would tie the two together, but it adds a layer of step definitions to maintain.

## Decision

- Expected behaviour is written as Gherkin scenarios in `docs/<capability>/<feature>.feature`, next to the feature description. Unit tests are secondary.
- Each scenario has an id containing its path: `@id:<capability>/<feature>/<scenario-slug>`. Anyone reading a test can find the feature from it.
- Tests reference the id loosely, usually in a comment. Several tests may cover one scenario.
- Scenarios that tests cannot prove are tagged `@manual` with a written reason. This should be exceptional.
- `scripts/check_scenarios.py` checks the links in CI.
- `main` describes only what exists, so docs and code are merged together.

## Consequences

- The check proves that a reference exists, not that the test covers every example. That is judged in review.
- Renaming a scenario, feature or capability means updating its ids in tests. The check reports any that were missed.
- The check fails on a branch until its new scenarios are implemented.
