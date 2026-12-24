# Minimal agent instructions

Agent instructions are loaded into every session, go stale easily and drift apart when repeated. `AGENTS.md` therefore holds only important points agents cannot work out themselves or keep getting wrong, and guidance for a kind of work lives in `.claude/skills/`, where it loads only when relevant. We do not use `CLAUDE.md`, because Claude Code reads `AGENTS.md` when a project has no `CLAUDE.md`.

## Consequences

- Adding a `CLAUDE.md` would stop Claude Code from loading `AGENTS.md` by default.
- Repo skills cover only what is specific to BeSave. General ones, such as grilling and the ADR format, come from the developer's `nuff-skills` plugin. Without it, existing ADRs show the format.
