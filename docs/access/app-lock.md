# App lock

Protects the Ledger when someone else holds a User's unlocked phone.

## How it works

The app asks for the phone's fingerprint, face or PIN before it shows the Ledger. It asks when the app starts, and when it returns after being out of sight for 5 minutes or longer.

<img src="app-lock.png" width="260" alt="The locked app with a button to unlock it">

## Rules

- Nothing from the Ledger is visible while the app is locked, or in Android's recent apps view.
- On a phone without a screen lock, the app stays locked and asks the User to set one up.

## References

- [Scenarios](app-lock.feature)
- Code: [access/applock](../../app/src/main/kotlin/io/github/filipbe/besave/access/applock)
