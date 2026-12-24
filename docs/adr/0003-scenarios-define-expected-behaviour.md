# Scenarios define expected behaviour

User intent and feature expectations matter more than unit tests, which follow the shape of the code. We write them as Gherkin scenarios in `docs/<capability>/<feature>.feature`, and tests reference them loosely, usually in a comment, through an id that leads back to the feature: `@id:<capability>/<feature>/<scenario-slug>`. `scripts/check_scenarios.py` enforces the links in CI, and the rare scenario that tests cannot prove is tagged `@manual` with a written reason.

## Considered Options

- **Executable Gherkin**: a stronger link, but it adds a layer of step definitions to maintain.
- **Links kept by convention only**: they would drift silently.

## Consequences

- The check proves that a reference exists, not that the tests cover every example. That is judged in review.
- `main` describes only what exists, so docs and code merge together, and the check fails on a branch until its new scenarios are implemented.
