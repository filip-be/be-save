# Simple code over early abstraction

## Context

A human must be able to read and maintain all the code. Agents tend to generalise early, and a wrong abstraction is harder to remove than duplication.

## Decision

Readability comes first, and we follow [AHA programming](https://kentcdodds.com/blog/aha-programming) (Avoid Hasty Abstractions):

- Prefer duplication until the shared concept is obvious and has a name in the domain.
- Use judgement, not a count of repetitions.
- When shared code starts gaining flags or conditions for its callers, inline it again.

We rejected a "rule of three" because repetition alone does not show that two pieces of code change for the same reason.

## Consequences

- Some duplication is deliberate and is not a defect in review.
- A fix in duplicated code may be needed in several places.
