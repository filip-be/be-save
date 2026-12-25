# Restoring files

Brings back an earlier version of a file that a faulty app or a mistake has damaged.

## How it works

All Users sign out of the app first. Otherwise their phones merge the damaged data back in. Changes that had not synced are lost.

Owning the subscription does not give access to the data, so you give yourself a role and remove it afterwards.

```sh
az login
storage=$(az storage account list --resource-group rg-besave --query "[0].id" --output tsv)
account=$(basename $storage)
me=$(az ad signed-in-user show --query id --output tsv)
az role assignment create --role "Storage Blob Data Contributor" --assignee $me --scope $storage

file=categories.json # or transactions-2026-12.json, for what was added in that month
az storage blob list --account-name $account --auth-mode login --container-name ledger --prefix $file \
  --include v --query "[].[versionId, isCurrentVersion, properties.lastModified]" --output table

version=<versionId of the last good one>
az storage blob download --account-name $account --auth-mode login --container-name ledger \
  --name $file --version-id $version --file restored
az storage blob upload --account-name $account --auth-mode login --container-name ledger \
  --name $file --file restored --overwrite

az lock delete --name keep-ledger --resource $storage
az role assignment delete --assignee $me --scope $storage --role "Storage Blob Data Contributor"
az lock create --name keep-ledger --lock-type CanNotDelete --resource $storage
```

Then everyone signs in again.

Azure counts a version's 365 days from the day it was written, not from the day it was replaced. A version older than that disappears from the list about a day after someone replaces it. For another 30 days you can undelete it in the portal, so check soon after something looks wrong.

## References

- [Scenarios](restoring-files.feature)
