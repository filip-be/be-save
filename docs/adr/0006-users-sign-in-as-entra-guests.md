---
status: accepted
---

# Users sign in with Google as Microsoft Entra guests

Azure RBAC only works with identities Microsoft Entra knows, while Users must sign in with their Google accounts and must never need Microsoft Authenticator. BeSave has only two Users, so we invite each as a guest into a directory made for this purpose and connect that directory to Google. A trial on a real phone in December 2026 showed that it works.

Entra's security defaults stay on, as they are in a new directory. Only if they make Users register Authenticator do we decide whether to turn them off or to choose another option below.

## Considered Options

- **Exchanging Google's token for an Azure token** (workload identity federation): shows no Microsoft screens at all, but it is documented for services, not for people.
- **Our own API that checks the Google sign-in**: proven in folk-ms, but adds a server to maintain.

## Consequences

- Each new User is invited and given access by hand, which suits a few people and not many.
- Google has to be connected before guests are invited, or their invitations settle on another sign-in method.
- Entra may offer an invited User a code by email instead of Google. The onboarding describes a one-time fix.
- Only Gmail accounts sign in with Google. Someone with another account, such as a Microsoft one, can be invited too, but then Microsoft chooses how they sign in.
- The directory is administered with a separate account that has a second factor and is not used in the app.
