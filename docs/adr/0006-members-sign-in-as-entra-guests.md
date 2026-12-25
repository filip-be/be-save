---
status: proposed
---

# Members sign in with Google as Microsoft Entra guests

Azure RBAC only works with identities Microsoft Entra knows, while Members must sign in with their Google accounts and must never need Microsoft Authenticator. We invite both as guests into a directory made for this purpose, connect that directory to Google, and turn off its security defaults, which could demand Authenticator. Google's own two-step verification protects the Members. This stays proposed until it passes a trial on a real phone.

## Considered Options

- **Exchanging Google's token for an Azure token** (workload identity federation): shows no Microsoft screens at all, but it is documented for services, not for people. First alternative if the trial fails.
- **Our own API that checks the Google sign-in**: proven in folk-ms, but adds a server to maintain.

## Consequences

- With security defaults off, nothing in the directory enforces a second factor by itself except Microsoft's mandatory one for Azure administration. The directory therefore holds one separate admin account with a second factor, and no other users than the two guests.
- Google has to be connected before the guests are invited, or their invitations settle on another sign-in method.
- Only Gmail accounts can become Members.
