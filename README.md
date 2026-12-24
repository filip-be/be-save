# BeSave

An expense tracking app. The stack is not chosen yet.

- What the system does: `docs/<capability>/`
- Why it is built this way: [docs/ADR/](docs/ADR/)

## Check scenarios

Verifies that every scenario in `docs/` is referenced by a test. Needs Python 3, no packages. CI runs it on every pull request.

```sh
python3 scripts/check_scenarios.py
```
