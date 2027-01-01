# Sign-in

The Ledger holds private financial data, so only its Users may open it. They use the Google accounts they already have.

## How it works

A User signs in with Google once per phone. The phone then downloads the Ledger. The User stays signed in as long as the app syncs at least once every 90 days, which is Microsoft's limit. If the sign-in expires, or the Administrator ends it, the User can keep using the Ledger on the phone, and the app asks them to sign in again before it syncs.

Signing out removes the Ledger from the phone, ends its [Bank Connections](../banks/bank-accounts.md) and disconnects [Gmail](../orders/finding-orders.md). If some changes have not synced yet, the app says so first and lets the User cancel.

<img src="sign-in.png" width="260" alt="The first screen with a button to sign in with Google">

## Rules

- Only invited accounts can open the Ledger. Azure enforces this, not the app.
- Users with a Gmail account sign in on Google's page and never need Microsoft Authenticator. If the Administrator invites someone with another account, such as a Microsoft one, Microsoft chooses how they sign in, for example with a password or an email code.
- The first sign-in needs an internet connection.
- The Ledger is never part of Android's backups or phone-to-phone transfers. A new phone gets it by signing in.

## Out of scope

- Inviting or removing Users in the app. The Administrator does that in Azure.

## Try it by hand

The scenarios below need real accounts and phones. Run them for both Users, on their own phones, with security defaults on.

1. `user-signs-in-with-google`: sign in with a Gmail account. Google's own page must handle it. Microsoft must not ask for Authenticator, not even in a step you can skip, nor for a password or an email code. If it does, see [the onboarding](../infra/onboarding.md#if-a-user-gets-a-code-by-email-instead-of-google). A one-time consent screen is fine. The app then downloads the Ledger.
2. `stays-signed-in`: open the app the next day. It must sync without asking to sign in.
3. `stranger-is-refused`: sign out, then sign in with a Google account that was not invited. Microsoft's page or the app must refuse it. First add that account as a test user in Google ([step 4 of the onboarding](../infra/onboarding.md)), or Google refuses it before Microsoft can.

Open the app once more after 8 days. Google ends some authorizations of apps in testing after 7 days, and this shows that ours is not affected.

If anything fails, stop and decide what to do next, as [ADR 0006](../adr/0006-users-sign-in-as-entra-guests.md) describes.

Also rehearse [restoring a file](../infra/restoring-files.md) with `categories.json`.

## References

- [Scenarios](sign-in.feature)
- Code: [access/signin](../../app/src/main/kotlin/io/github/filipbe/besave/access/signin)
- [How to set it up](../infra/onboarding.md)
- [ADR 0006: Users sign in as Entra guests](../adr/0006-users-sign-in-as-entra-guests.md)
