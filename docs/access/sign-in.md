# Sign-in

The Ledger holds private financial data, so only its two Members may open it. They use the Google accounts they already have.

## How it works

A Member signs in with Google once per phone and stays signed in. The phone then downloads the Ledger. If the sign-in expires, the Member can keep using the Ledger on the phone, and the app asks them to sign in again before it syncs.

Signing out removes the Ledger from the phone. If some changes have not synced yet, the app says so first and lets the Member cancel.

## Rules

- Only the two invited Google accounts can open the Ledger. Azure enforces this, not the app.
- Members never need Microsoft Authenticator.
- The first sign-in needs an internet connection.
- The Ledger is never part of Android's backups or phone-to-phone transfers. A new phone gets it by signing in.

## Out of scope

- Inviting or removing Members in the app. An administrator does that in Azure.

## References

- [Scenarios](sign-in.feature)
- [ADR 0006: Members sign in as Entra guests](../adr/0006-members-sign-in-as-entra-guests.md)
