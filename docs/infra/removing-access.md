# Removing access

Keeps someone out of the Ledger when they should no longer be a User. Access cannot be taken from a single phone, so a User who lost theirs is removed and invited again.

## How it works

```sh
az login
user=$(az ad user list --filter "mail eq 'someone@gmail.com'" --query "[0].id" --output tsv)
az ad user update --id $user --account-enabled false
az rest --method POST --url "https://graph.microsoft.com/v1.0/users/$user/revokeSignInSessions"

# The delete lock may also protect role assignments, so lift it for a moment.
storage=$(az storage account list --resource-group rg-besave --query "[0].id" --output tsv)
az lock delete --name keep-ledger --resource $storage
az role assignment delete --assignee $user --scope "$storage/blobServices/default/containers/ledger"
az lock create --name keep-ledger --lock-type CanNotDelete --resource $storage
```

The phone keeps the copy it already has.

Microsoft does not promise that revoking sessions works for guests, so never enable a blocked account again: the lost phone could get back in with it. Give a User who lost a phone a new account instead. Delete the old one with `az ad user delete --id $user`, then repeat these parts of the [onboarding](onboarding.md): the invitation (step 4), the assignment to the app (the last loop of step 5) and the role (step 9) for that User. For the assignment, find the app again with:

```sh
app_principal=$(az ad sp list --display-name BeSave --query "[?displayName=='BeSave'].id" --output tsv)
```

### Banks on a lost phone

Whoever opens the phone could still import from the banks connected on it, though never move money. The User deletes their application in [Enable Banking's Control Panel](https://enablebanking.com/cp/applications), which cuts the phone off, and registers a new one on the new phone, see [Bank accounts](../banks/bank-accounts.md).

## References

- [Scenarios](removing-access.feature)
