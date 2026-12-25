# Sign-in

The Ledger holds private financial data, so only its Users may open it. They use the Google accounts they already have.

## How it works

A User signs in with Google once per phone. The phone then downloads the Ledger. The User stays signed in as long as the app syncs at least once every 90 days, which is Microsoft's limit. If the sign-in expires, or an administrator ends it, the User can keep using the Ledger on the phone, and the app asks them to sign in again before it syncs.

Signing out removes the Ledger from the phone. If some changes have not synced yet, the app says so first and lets the User cancel.

For now the app has no Ledger to show. Instead it says who is signed in and proves that they can write, list and read files where the Ledger will be kept.

## Rules

- Only invited Google accounts can open the Ledger. Azure enforces this, not the app.
- Users never need Microsoft Authenticator.
- The first sign-in needs an internet connection.
- The Ledger is never part of Android's backups or phone-to-phone transfers. A new phone gets it by signing in.

## Out of scope

- Inviting or removing Users in the app. An administrator does that in Azure.

## References

- [Scenarios](sign-in.feature)
- Code: [access/signin](../../app/src/main/kotlin/io/github/filipbe/besave/access/signin)
- [How to set up and try the sign-in](../../infra/azure/README.md)
- [ADR 0006: Users sign in as Entra guests](../adr/0006-users-sign-in-as-entra-guests.md)
