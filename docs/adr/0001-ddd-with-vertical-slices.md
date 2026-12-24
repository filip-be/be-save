# DDD with vertical slices

One human developer has to understand code that agents largely write, so everything about a feature should be easy to find. Each capability is a folder in `docs/` and a code module of the same name, and each feature is one vertical slice inside it, written in the language of the root `CONTEXT.md` with domain rules kept free of I/O. We start with a single bounded context and use tactical patterns (aggregates, value objects, repositories, domain events) only when a real rule needs them.

## Considered Options

- **Full tactical DDD by default**: too much ceremony for simple features.
- **A bounded context per capability from day one**: more mapping code before the language has diverged. We split when the same word starts to mean different things.

## Consequences

- Slices may contain similar code, see [ADR 0002](0002-simple-code-over-early-abstraction.md).
- Features will not all look the same inside.
