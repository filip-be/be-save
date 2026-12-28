---
status: proposed
---

# Read Orders from Gmail, on the phone

Allegro gives buyers [no API for their purchases](https://github.com/allegro/allegro-api/issues/11283), and its terms forbid scraping. PayU and similar services tell a buyer only by email who got the money. Almost every online payment leaves such an email, in the mailbox of whoever paid. So each User can connect their own Gmail, and their phone searches it for the email through Google's API, by the amount and the days around the payment. There is still no server and no secret in the app: Google recognises it by its package name and signing certificate.

Reading mail is a restricted permission. We do not have the app verified by Google, because apps for a few people who know each other are [exempt](https://developers.google.com/identity/protocols/oauth2/production-readiness/restricted-scope-verification). The trial shows which of these works on Android, in this order:

1. A published but unverified project: a warning that each User accepts once.
2. A project in testing, with each User as a test user: access [ends after seven days](https://developers.google.com/identity/protocols/oauth2), so each of them gives it again every week. This would still be acceptable.

The decision is accepted once a trial with the real accounts and emails of all Users has worked.

## Considered Options

- **[Personal mode](https://developers.google.com/identity/protocols/oauth2/production-readiness/brand-verification)** at Google: no warning, but only the account that created the project can give access. Allegro's emails may all come to one mailbox, but Payment Notices go to whoever paid.
- **Saving all such emails as Orders in advance**: no search for each payment, but it reads far more mail than the payments in question need.
- **Allegro's data export**: official, but requested by hand, and it can take days to arrive.
- **IMAP with an app password**: needs no project at Google, but the phone would keep a password that opens the whole mailbox.
- **Allegro's internal web interface**: the best data, but against the terms, and it risks the account.
- **Sharing single emails with the app**: no permission at all, but work for each Order.

## Consequences

- In the worst case, each User allows access again every week.
- A payment can wait until the phone of the User who paid has looked for its email.
- Google's permission covers the whole mailbox. What BeSave searches for and reads is a promise of the code, not of Google. For new Merchants, it also searches among the emails of all senders, so it can come across an unrelated one with the same amount. What it reads there stays on the phone unless the User keeps it.
- Anyone can send an email that looks like one from Allegro. BeSave decides nothing by itself from an email whose sender Gmail did not confirm.
- An email is not an interface. Its sender can change it at any time, and then the payments go back to a plain Review.
