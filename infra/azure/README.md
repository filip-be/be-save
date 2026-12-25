# Azure, sign-in and releases

[main.bicep](main.bicep) describes the storage and the budget alert. Everything else is set up once, by hand, in the order below. The reasons are in [ADR 0005](../../docs/adr/0005-phones-sync-files-in-azure-storage.md) and [ADR 0006](../../docs/adr/0006-users-sign-in-as-entra-guests.md).

You need `az`, `gh`, `openssl` and a JDK. The commands are for bash and keep values in shell variables, so use one terminal for a whole part. In Git Bash on Windows, first run `export MSYS_NO_PATHCONV=1`.

## Before the first deployment

Do steps 1 to 7 before the workflows reach `main`.

### 1. Create the app signing key

```sh
keytool -genkeypair -keystore besave.jks -alias besave -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=BeSave"
```

Save `besave.jks` and its password in your password manager. Android accepts an update only if the same key signed it, so losing the key means that everyone has to reinstall the app.

### 2. Protect the GitHub environments

A workflow would create a missing environment itself, without any protection.

```sh
repo=filip-be/be-save
for environment in production release; do
  gh api -X PUT "repos/$repo/environments/$environment" --input - <<EOF
{ "reviewers": [{ "type": "User", "id": $(gh api user --jq .id) }],
  "deployment_branch_policy": { "protected_branches": false, "custom_branch_policies": true } }
EOF
  gh api -X POST "repos/$repo/environments/$environment/deployment-branch-policies" -f name=main
done

base64 < besave.jks | gh secret set SIGNING_KEYSTORE --repo $repo --env release
gh secret set SIGNING_PASSWORD --repo $repo --env release
gh secret set BUDGET_EMAIL --repo $repo --env production
gh variable set SIGNATURE_HASH --repo $repo --body "$(
  keytool -exportcert -keystore besave.jks -alias besave | openssl sha1 -binary | openssl base64)"
```

`BUDGET_EMAIL` receives the budget alert. It is a secret only because the logs of a public repository are public.

### 3. Create the Azure directory and subscription

1. Sign up at [azure.microsoft.com](https://azure.microsoft.com) with a separate account that you use only for administration. This creates a new directory and a subscription.
2. Upgrade the subscription to pay-as-you-go right away. Otherwise Azure switches it off after 30 days.
3. Turn on a second factor for the account.
4. In the [Entra admin center](https://entra.microsoft.com), under Overview > Properties, check that security defaults are on.

```sh
az login
directory=$(az account show --query tenantId --output tsv)
subscription=$(az account show --query id --output tsv)
az provider register --namespace Microsoft.Storage
az provider register --namespace Microsoft.Consumption
```

### 4. Connect Google, then invite the Users

Connect Google first. An invitation sent earlier settles on another sign-in method.

1. In the [Google Cloud console](https://console.cloud.google.com), create a project and open Google Auth Platform. Choose Get started and pick the audience External.
2. Under Branding, add the authorized domain `microsoftonline.com`. The homepage, privacy policy and logo can stay empty.
3. Under Audience, leave the publishing status on Testing and add the Gmail address of each User as a test user. Publishing would need a homepage and a privacy policy.
4. Under Clients, create a client of type Web application with these authorized redirect URIs. The Entra admin center shows the directory id and name on its Overview page.
   - `https://login.microsoftonline.com`
   - `https://login.microsoftonline.com/te/<directory id>/oauth2/authresp`
   - `https://login.microsoftonline.com/te/<directory name>.onmicrosoft.com/oauth2/authresp`
5. In the Entra admin center, open External Identities > All identity providers, choose Configure next to Google, and enter the client's id and secret.

Then invite each User. The name you give here is the one the app shows.

```sh
directory=$(az account show --query tenantId --output tsv)
invite() {
  az rest --method POST --url https://graph.microsoft.com/v1.0/invitations --query invitedUser.id --output tsv --body "{
    \"invitedUserEmailAddress\": \"$1\", \"invitedUserDisplayName\": \"$2\",
    \"inviteRedirectUrl\": \"https://myapps.microsoft.com/?tenantid=$directory\" }"
}
user1=$(invite someone@gmail.com "Someone")
user2=$(invite someone.else@gmail.com "Someone Else")
```

They don't have to do anything yet. Signing in to the app accepts the invitation.

### 5. Register the app

```sh
hash=$(gh variable get SIGNATURE_HASH --repo $repo)
encoded_hash=$(printf %s "$hash" | sed 's/+/%2B/g; s,/,%2F,g; s/=/%3D/g')
app=$(az ad app create --display-name BeSave --sign-in-audience AzureADMyOrg \
  --public-client-redirect-uris "msauth://io.github.filipbe.besave/$encoded_hash" --query appId --output tsv)
app_principal=$(az ad sp create --id $app --query id --output tsv)

# What the app may do for a signed-in User: open Azure Storage, and see who they are.
allow() {
  scope_id=$(az ad sp show --id $1 --query "oauth2PermissionScopes[?value=='$2'].id" --output tsv)
  az ad app permission add --id $app --api $1 --api-permissions "$scope_id=Scope"
}
storage_api=e406a681-f3d4-42a8-90b6-c2b029497af1
graph_api=00000003-0000-0000-c000-000000000000
az ad sp show --id $storage_api --query displayName || az ad sp create --id $storage_api
allow $storage_api user_impersonation
allow $graph_api openid
allow $graph_api profile
allow $graph_api offline_access
sleep 30
az ad app permission admin-consent --id $app

# Only assigned Users may sign in.
az ad sp update --id $app_principal --set appRoleAssignmentRequired=true
for user in $user1 $user2; do
  az rest --method POST --url "https://graph.microsoft.com/v1.0/servicePrincipals/$app_principal/appRoleAssignedTo" --body "{
    \"principalId\": \"$user\", \"resourceId\": \"$app_principal\",
    \"appRoleId\": \"00000000-0000-0000-0000-000000000000\" }"
done
```

In the Entra admin center, check under App registrations > BeSave > API permissions that all four are granted.

### 6. Create the deploy identity

It may change only `rg-besave`, and only a job in this repository's `production` environment can use it.

```sh
az group create --name rg-besave --location polandcentral
deploy_app=$(az ad app create --display-name "BeSave deployment" --query appId --output tsv)
deploy_principal=$(az ad sp create --id $deploy_app --query id --output tsv)
az role assignment create --role Contributor --assignee-object-id $deploy_principal \
  --assignee-principal-type ServicePrincipal --scope "/subscriptions/$subscription/resourceGroups/rg-besave"

# GitHub names repositories created after July 15, 2026 together with their ids.
subject=$(gh api repos/$repo --jq '"repo:\(.owner.login)@\(.owner.id)/\(.name)@\(.id):environment:production"')
az ad app federated-credential create --id $deploy_app --parameters "{
  \"name\": \"github-production\", \"issuer\": \"https://token.actions.githubusercontent.com\",
  \"subject\": \"$subject\", \"audiences\": [\"api://AzureADTokenExchange\"] }"
```

If the deployment later fails to sign in to Azure, the error shows the subject that GitHub really sent. The credential must contain exactly that.

### 7. Tell GitHub about it

```sh
gh variable set ENTRA_DIRECTORY_ID --repo $repo --body $directory
gh variable set ENTRA_APP_ID --repo $repo --body $app
gh variable set AZURE_DEPLOY_APP_ID --repo $repo --body $deploy_app
gh variable set AZURE_SUBSCRIPTION_ID --repo $repo --body $subscription
gh variable set BUDGET_START_DATE --repo $repo --body "$(date +%Y-%m-01)"
```

None of these is a secret.

## The first deployment and release

### 8. Deploy

Merging to `main` starts the workflow "Deploy infrastructure". If a new month has begun since step 7, set `BUDGET_START_DATE` again first, because Azure refuses a new budget that starts in the past. After the first deployment, never change it. Approve the run, then:

```sh
az login
repo=filip-be/be-save
storage=$(az storage account list --resource-group rg-besave --query "[0].id" --output tsv)
ledger_url=$(az storage account show --ids $storage --query primaryEndpoints.blob --output tsv)ledger
gh variable set LEDGER_URL --repo $repo --body $ledger_url
```

The budget is 20 in the currency of your Azure bill. Check in the portal that this is PLN.

### 9. Let the Users open the Ledger

```sh
container="$storage/blobServices/default/containers/ledger"
for email in someone@gmail.com someone.else@gmail.com; do
  user=$(az ad user list --filter "mail eq '$email'" --query "[0].id" --output tsv)
  az role assignment create --role "Storage Blob Data Contributor" \
    --assignee-object-id $user --assignee-principal-type User --scope $container
done
az lock create --name keep-ledger --lock-type CanNotDelete --resource $storage
```

New roles can take a few minutes to work.

### 10. Release

Run the workflow "Release" on `main`, approve it, and install `besave.apk` from the GitHub Release on both phones.

Versions are `major.minor.build`. To change the first two, edit [version.txt](../../version.txt) in a pull request. The workflow counts the builds, starting from 0 for each new `major.minor`. Never lower the version, because Android refuses to install an older one over a newer one.

## Try the sign-in

These steps prove the scenarios of [sign-in](../../docs/access/sign-in.md) that tests cannot. Run them for both Users, on their own phones, with security defaults on.

1. `user-signs-in-with-google`: sign in. Google's own page must handle it. Microsoft must not ask for Authenticator, not even in a step you can skip, nor for a password or an email code. A one-time consent screen is fine. The app then shows the User's name and that they can write, list and read files.
2. `stays-signed-in`: open the app the next day. It must show the same without asking to sign in.
3. `stranger-is-refused`: sign out, then sign in with a Google account that was not invited. Microsoft's page or the app must refuse it. First add that account as a test user in Google (step 4), or Google refuses it before Microsoft can.

Open the app once more after 8 days. Google ends some authorizations of apps in testing after 7 days, and this shows that ours is not affected.

If all of it passes, set the status of ADR 0006 to `accepted`. If anything fails, stop and decide what to do next, as the ADR describes.

Also rehearse [restoring a file](#restore-a-damaged-file) with `access-check.txt`.

## Remove a User or a lost phone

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

Microsoft does not promise that revoking sessions works for guests, so never enable a blocked account again: the lost phone could get back in with it. Give a User who lost a phone a new account instead. Delete the old one with `az ad user delete --id $user`, then repeat the invitation (step 4), the assignment to the app (the last loop of step 5) and the role (step 9) for that User. For the assignment, find the app again with:

```sh
app_principal=$(az ad sp list --display-name BeSave --query "[?displayName=='BeSave'].id" --output tsv)
```

## Restore a damaged file

All Users sign out of the app first. Otherwise their phones merge the damaged data back in. Changes that had not synced are lost.

Owning the subscription does not give access to the data, so you give yourself a role and remove it afterwards.

```sh
az login
storage=$(az storage account list --resource-group rg-besave --query "[0].id" --output tsv)
account=$(basename $storage)
me=$(az ad signed-in-user show --query id --output tsv)
az role assignment create --role "Storage Blob Data Contributor" --assignee $me --scope $storage

file=access-check.txt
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

## Later

- Before Google's 2027 rule for apps outside the Play Store reaches Poland, register the application id `io.github.filipbe.besave` and the signing key with Google: through the Play account, or with a free limited distribution account.
- Give Play App Signing the same key, so that the versions from Play and GitHub can replace each other and the sign-in keeps working.
