---
status: proposed
---

# Each phone reads its User's banks through Enable Banking

Only licensed companies may use the banks' own interfaces, so BeSave needs one in between. Each User registers their own application with Enable Banking, and its private key is created in the secure hardware of their phone and can never leave it. The phone then reads that User's banks itself, so there is still no server, and no single place that opens everyone's banks.

The decision is accepted once a trial with the Users' real banks has worked.

## Considered Options

- **A server on Azure Functions that keeps the keys**: imports every night without anyone opening the app, but adds a server to maintain, and whoever breaks into it reads all banks.
- **Statement files exported by hand**: needs nobody in between, but every bank has its own format, and each import is manual work.
- **open-banking.io or Lunch Flow**: easier to set up, but they cost money, one more company sees the transactions, and we could not confirm that they cover the Users' Polish banks.
- **finAPI, Salt Edge, Kontomatik**: priced or meant for companies. GoCardless is reported to accept no new customers.

## Consequences

- Enable Banking is free here only because of [its terms](https://enablebanking.com/terms/) for private use, as read in December 2026. They cover accounts of the person who linked them, so Users cannot share one registration. Enable Banking may limit the number of accounts or end the access.
- Every account is linked twice: once in Enable Banking's Control Panel, which allows the application to see it, and once in BeSave.
- A new phone has a new key, so its User registers again and connects their banks again.
- BeSave sends none of the headers that say that a User is present. Enable Banking accepts either all that a bank requires or none, and one of them is the User's public IP address, which a phone does not know without asking yet another service. So banks treat every import as one in the background, and [many allow only four a day](https://enablebanking.com/docs/faq/).
- Enable Banking sends the browser only to web addresses, not into an app. So GitHub Pages serves a page from this repository that opens BeSave. GitHub sees the code of the login, which is useless without the key on the phone. Changing the page's address means that every User has to add it to their registration.
- Imports happen only while the app is open. Users log in to each bank again when its Bank Connection ends, usually after 180 days.
- What a bank reports is stored in the Ledger, where all Users see it.
