# DDD with vertical slices

## Context

The code has to stay understandable to one human developer while agents write much of it. Finding everything about a feature should not require knowing the technical layers. Full tactical DDD would add a lot of ceremony to simple features.

## Decision

- A **capability** is something the system can do for its user, such as `transactions`. It has a folder in `docs/` and a code module with the same name.
- A **feature** is one vertical slice inside a capability. Its code stays together instead of being spread over technical layers.
- Code uses the terms from the root `CONTEXT.md` glossary.
- Domain rules are kept free of I/O.
- Tactical patterns (aggregates, value objects, repositories, domain events) are used only when a real rule needs them.
- The system starts as a single bounded context. We split it when the same word starts to mean different things in different capabilities.

## Consequences

- A feature is found under the same name in docs and code.
- Slices may contain similar code. See [ADR 0002](0002-simple-code-over-early-abstraction.md).
- Not every feature will look the same inside, because patterns appear only where needed.
