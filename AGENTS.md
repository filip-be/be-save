# BeSave

- Add to this file only what agents repeatedly get wrong.
- Use the domain terms from `CONTEXT.md` in docs, scenarios and code. Add a term there as soon as it is settled.
- Add an ADR in `docs/adr/` when a decision is hard to reverse, would surprise a future reader and was a real trade-off. Skip it if any of the three is missing.
- While planning (including `/grill-me`), use the `capabilities` skill to write capability docs, scenarios and glossary terms straight into the repo as decisions settle, and link them from the plan. Write no code until the user approves the plan.
- Keep `docs/privacy.html` and `docs/terms.html` true. Whenever a change affects what BeSave stores, where or how long, who can see it, or which services it contacts, update them and their "Last changed" date in the same pull request.
- Software is art. There is beauty and elegance in code. Simplicity is beauty.
- Run `/adversarial-review` with the host subagent as the Reviewer. Do not check for Copilot CLI or ask.
