---
status: proposed
---

# Users sign in with Google as Microsoft Entra guests

Azure RBAC only works with identities Microsoft Entra knows, while Users must sign in with their Google accounts and must never need Microsoft Authenticator. BeSave has only two Users, so we invite each as a guest into a directory made for this purpose and connect that directory to Google. This stays proposed until it passes a trial on real phones.

The trial runs with Entra's security defaults on, as they are in a new directory. Only if they make Users register Authenticator do we decide whether to turn them off or to choose another option below.

## Considered Options

- **Exchanging Google's token for an Azure token** (workload identity federation): shows no Microsoft screens at all, but it is documented for services, not for people.
- **Our own API that checks the Google sign-in**: proven in folk-ms, but adds a server to maintain.

## Consequences

- Each new User is invited and given access by hand, which suits a few people and not many.
- Google has to be connected before guests are invited, or their invitations settle on another sign-in method.
- Entra offers Google only while a self-service sign-up flow is attached to the app. So a stranger can create a guest account in the directory, but it opens nothing: the Administrator assigns the app and the role on the Ledger by hand.
- Only Gmail accounts can become Users.
- The directory is administered with a separate account that has a second factor and is not used in the app.
