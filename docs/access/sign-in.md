# Sign-in

The Ledger holds private financial data, so only its Users may open it. They use the Google accounts they already have.

## How it works

A User signs in with Google once per phone. The User stays signed in as long as they open the app at least once every 90 days, which is Microsoft's limit. If the sign-in expires, or an administrator ends it, the app asks them to sign in again.

For now the app has no Ledger to show. Instead it says who is signed in and proves that they can write, list and read files where the Ledger will be kept.

## Rules

- Only invited Google accounts can open the Ledger. Azure enforces this, not the app.
- Users never need Microsoft Authenticator.
- The first sign-in needs an internet connection.
- The Ledger is never part of Android's backups or phone-to-phone transfers. A new phone gets it by signing in.

## Out of scope

- Inviting or removing Users in the app. An administrator does that in Azure.

## Try it by hand

The scenarios below need real accounts and phones. Run them for both Users, on their own phones, with security defaults on.

1. `user-signs-in-with-google`: sign in. Google's own page must handle it. Microsoft must not ask for Authenticator, not even in a step you can skip, nor for a password or an email code. A one-time consent screen is fine. The app then shows the User's name and that they can write, list and read files.
2. `stays-signed-in`: open the app the next day. It must show the same without asking to sign in.
3. `stranger-is-refused`: sign out, then sign in with a Google account that was not invited. Microsoft offers to create an account. Accept, because a real stranger could do the same. Microsoft's page or the app must then refuse it. First add that account as a test user in Google ([step 4 of the onboarding](../infra/onboarding.md)), or Google refuses it before Microsoft can. Afterwards, delete the guest that this created in Entra.

Open the app once more after 8 days. Google ends some authorizations of apps in testing after 7 days, and this shows that ours is not affected.

If all of it passes, set the status of ADR 0006 to `accepted`. If anything fails, stop and decide what to do next, as the ADR describes.

Also rehearse [restoring a file](../infra/restoring-files.md) with `access-check.txt`.

## References

- [Scenarios](sign-in.feature)
- Code: [access/signin](../../app/src/main/kotlin/io/github/filipbe/besave/access/signin)
- [How to set it up](../infra/onboarding.md)
- [ADR 0006: Users sign in as Entra guests](../adr/0006-users-sign-in-as-entra-guests.md)
