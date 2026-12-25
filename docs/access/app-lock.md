# App lock

Protects the Ledger when someone else holds a Member's unlocked phone.

## How it works

The app asks for the phone's fingerprint, face or PIN before it shows the Ledger. It asks when the app starts, and when it returns after being out of sight for 5 minutes or longer.

## Rules

- Nothing from the Ledger is visible while the app is locked, or in Android's recent apps view.
- On a phone without a screen lock, the app stays locked and asks the Member to set one up.

## References

- [Scenarios](app-lock.feature)
