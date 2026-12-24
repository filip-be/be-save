# Minimal agent instructions

## Context

Instructions for agents are loaded into every session, go stale easily and tend to repeat the documentation. Keeping the same rules in several files makes them drift apart.

## Decision

- `AGENTS.md` holds only important points agents cannot work out themselves or keep getting wrong.
- `CLAUDE.md` is not used. Claude Code reads `AGENTS.md` when a project has no `CLAUDE.md`.
- Guidance for a kind of work lives in `.claude/skills/` and loads only when relevant. Skills do not depend on personal plugins.
- `README.md` files are for developers: how to run the code in that folder, kept minimal.
- ADRs hold the reasons. Skills hold the instructions.

## Consequences

- Adding a `CLAUDE.md` would stop Claude Code from loading `AGENTS.md` by default.
- Agents that do not support `.claude/skills/` have to be pointed to the skills.
