---
name: implementation
description: How BeSave code is structured, kept simple and tested against scenarios. Use before writing, changing, refactoring or reviewing any application code or tests, including when implementing a plan.
---

# Implementation

The developer has to read and maintain this code. When two solutions work, choose the one that is easier to read.

## Before coding

Read the feature's `.md` and `.feature` in `docs/<capability>/`, and `CONTEXT.md`. If the change alters expected behaviour the docs don't describe yet, update them first with the `capabilities` skill.

## Structure

- One module per capability, named as in `docs/`. One slice per feature inside it, with its code kept together.
- Name things with the glossary's terms.
- Keep domain rules free of I/O, so they can be read and tested alone.
- Start with plain functions and data. Add an aggregate, value object, repository or domain event only when a real rule needs it, and be ready to name that rule.

## Abstractions

- Prefer duplication until the shared concept is obvious and has a domain name. Similar-looking code in two slices is fine.
- A simple flag in shared code is fine. Once its conditions get complicated, inline it instead.
- Don't add layers, interfaces, options or configuration for needs that don't exist yet.

## Tests

Reference the scenario in a comment before each test that covers it:

```
// @id:transactions/allegro-sync/skips-imported-purchases
```

- Together, the tests for a scenario must cover its whole outcome and all its examples. One scenario may need several tests.
- Put references only on tests that would fail if the scenario broke.
- Add unit tests without a scenario only where they earn their keep, such as for tricky logic.

## Before finishing

1. Run the tests and `python3 scripts/check_scenarios.py`.
2. Add or update the code link in the feature's `.md`.
3. If a screen changed, redraw the screenshots as the root `README.md` describes, look at them, and commit those that changed.
4. If a folder needs its own run instructions, put them in a minimal `README.md` there.
5. If the change adds a feature, raise the minor version in `version.txt`, as the root `README.md` describes under Versions.
