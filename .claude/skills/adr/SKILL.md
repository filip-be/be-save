---
name: adr
description: How BeSave records architecture decisions in docs/ADR. Use when planning or implementation settles a technical or structural decision that is costly to reverse or would surprise a future reader, or when changing or superseding an existing ADR.
---

# Architecture decision records

Write an ADR when there was a real choice between alternatives, and it is costly to reverse or would make a reader ask "why?". Skip library picks and conventions that are easy to change.

Before deciding, read the existing ADRs. If the new decision contradicts one, tell the user.

## Writing one

Create `docs/ADR/NNNN-short-slug.md`, using the next free number:

```md
# Short title of the decision

## Context

The problem and what constrains it.

## Decision

What we do. Mention a rejected alternative when someone is likely to suggest it again.

## Consequences

What gets easier, what gets harder.
```

Keep it under a page.

## Changing one

Fix wording in place. When the decision itself changes, write a new ADR and add this line under the title of the old one: `Superseded by [ADR NNNN](NNNN-slug.md).`
