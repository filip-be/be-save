---
status: proposed
---

# Read Allegro Orders from Gmail, on the phone

Allegro gives buyers [no API for their purchases](https://github.com/allegro/allegro-api/issues/11283), and its terms forbid scraping. Its confirmation emails list the items and sellers, so the phone of a User reads those from their Gmail through Google's API. There is still no server and no secret in the app: Google recognises it by its package name and signing certificate.

Reading mail is a restricted permission. We do not have the app verified by Google, because that is meant for public apps. It stays in Google's testing mode, where only listed people can allow it and the permission ends after seven days.

The decision is accepted once a trial with a User's real account and emails has worked.

## Considered Options

- **Allegro's data export**: official, but requested by hand, and it can take days to arrive.
- **IMAP with an app password**: no weekly consent, but the phone would keep a password that opens the whole mailbox.
- **Allegro's internal web interface**: the best data, but against the terms, and it risks the account.
- **Sharing single emails with the app**: no permission at all, but work for each Order.

## Consequences

- The User allows access again about once a week.
- Google's permission covers the whole mailbox. That BeSave looks only at Allegro's emails is a promise of the code, not of Google.
- An email is not an interface. Allegro can change it at any time, and then its payments go back to a plain Review.
