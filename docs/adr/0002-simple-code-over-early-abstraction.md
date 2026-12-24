# Simple code over early abstraction

A human must be able to read and maintain all the code, while agents tend to generalise early, and a wrong abstraction is harder to remove than duplication. We put readability first and follow [AHA programming](https://kentcdodds.com/blog/aha-programming) (Avoid Hasty Abstractions): prefer duplication until the shared concept is obvious and has a name in the domain. A simple flag in shared code is fine, but once its conditions get complicated we inline it again.

## Considered Options

- **Rule of three**: rejected, because repetition alone does not show that two pieces of code change for the same reason.

## Consequences

- Some duplication is deliberate, and a fix may be needed in several places.
