# Onboarding

Takes the Administrator from nothing to an app that Users can install and sign in to.

## How it works

[main.bicep](../../infra/azure/main.bicep) describes the storage, and a workflow deploys it. Everything else is set up once, by hand, in the order below.

You need `az`, `gh`, `openssl` and a JDK. The commands are for bash and keep values in shell variables, so use one terminal for a whole part. In Git Bash on Windows, first run `export MSYS_NO_PATHCONV=1`.

### Before the first deployment

Do steps 1 to 7 before the workflows reach `main`.

#### 1. Create the app signing key

```sh
keytool -genkeypair -keystore besave.jks -alias besave -keyalg RSA -keysize 4096 -validity 36500 -dname "CN=BeSave"
```

Save `besave.jks` and its password in your password manager. Android accepts an update only if the same key signed it, so losing the key means that everyone has to reinstall the app.

#### 2. Protect the GitHub environments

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
gh variable set SIGNATURE_HASH --repo $repo --body "$(
  keytool -exportcert -keystore besave.jks -alias besave | openssl sha1 -binary | openssl base64)"
```

#### 3. Create the Azure directory and subscription

1. Sign up at [azure.microsoft.com](https://azure.microsoft.com) with a separate account that you use only for administration. This creates a new directory and a subscription.
2. Upgrade the subscription to pay-as-you-go right away. Otherwise Azure switches it off after 30 days.
3. Turn on a second factor for the account.
4. In the [Entra admin center](https://entra.microsoft.com), under Overview > Properties, check that security defaults are on.

```sh
az login
directory=$(az account show --query tenantId --output tsv)
subscription=$(az account show --query id --output tsv)
az provider register --namespace Microsoft.Storage
```

#### 4. Connect Google, then invite the Users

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

#### 5. Register the app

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

#### 6. Create the deploy identity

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

#### 7. Tell GitHub about it

```sh
gh variable set ENTRA_DIRECTORY_ID --repo $repo --body $directory
gh variable set ENTRA_APP_ID --repo $repo --body $app
gh variable set AZURE_DEPLOY_APP_ID --repo $repo --body $deploy_app
gh variable set AZURE_SUBSCRIPTION_ID --repo $repo --body $subscription
```

None of these is a secret.

### The first deployment and release

#### 8. Deploy

Merging to `main` starts the workflow "Deploy infrastructure". The run waits for your approval. Approve the run, then:

```sh
az login
repo=filip-be/be-save
storage=$(az storage account list --resource-group rg-besave --query "[0].id" --output tsv)
ledger_url=$(az storage account show --ids $storage --query primaryEndpoints.blob --output tsv)ledger
gh variable set LEDGER_URL --repo $repo --body $ledger_url
```

#### 9. Let the Users open the Ledger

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

#### 10. Release

Run the workflow "Release" on `main`, approve it, and install `besave.apk` from the GitHub Release on both phones. Then [try the sign-in](../access/sign-in.md#try-it-by-hand).

The workflow chooses the version, see [Versions](../../README.md#versions).

#### 11. Turn on GitHub Pages

After a bank's login, the browser goes to [a page](../banks/login.html) that opens the app, and GitHub Pages serves it.

1. In the repository's Settings > Pages, choose the source "Deploy from a branch", then `main` and `/docs`.
2. After a few minutes, `https://filip-be.github.io/be-save/banks/login.html` shows a button to BeSave.

### Reading emails

#### 12. Let BeSave read Gmail

Users can connect their own Gmail, so that BeSave [finds out](../orders/finding-orders.md) what they paid for online. Google calls reading mail a restricted permission. Its verification is meant for public apps, and [Google exempts](https://developers.google.com/identity/protocols/oauth2/production-readiness/restricted-scope-verification) apps for a few people who know each other. They see a warning instead.

This takes a second Google project. The one from step 4 has to stay in testing, and this one should not.

1. In the [Google Cloud console](https://console.cloud.google.com), open the project menu at the top and create a new project, such as "BeSave Gmail". Make sure that it is selected in all the next steps. It needs no billing account.
2. Under APIs & Services > Library, find "Gmail API" and choose Enable.
3. Open Google Auth Platform and choose Get started. Enter the app name "BeSave" and your email address, and pick the audience **External**. Never pick Personal: then only your own account could connect, and it cannot be changed later.
4. Under Branding, enter the following and save. Leave the logo empty, and don't start the verification of the branding.
   - Home page: `https://filip-be.github.io/be-save/`
   - Privacy policy: `https://filip-be.github.io/be-save/privacy.html`
   - Terms of service: `https://filip-be.github.io/be-save/terms.html`
   - Authorized domain: `filip-be.github.io`
5. Under Data Access, choose Add or remove scopes, enter `https://www.googleapis.com/auth/gmail.readonly` as a scope added by hand, choose Update, and save.
6. Print the SHA-1 fingerprint of the certificate that signs the releases:

   ```sh
   gh variable get SIGNATURE_HASH --repo filip-be/be-save | openssl base64 -d |
     od -An -tx1 | tr -s ' \n' ':' | tr a-f A-F | sed 's/^://; s/:$//'
   ```

   It has 20 pairs of characters, such as `DA:39:A3:…`. `keytool -list -v -keystore besave.jks -alias besave` shows the same one after "SHA1:".
7. Under Clients, choose Create client and the type Android. Enter any name, the package name `io.github.filipbe.besave` and the fingerprint. Leave the option for AI agents off. BeSave needs nothing from the new client, because Google recognises the app by these two.
8. Under Audience, choose Publish app and confirm. The status is now "In production". Google may say that the app needs verification. Don't submit it. Up to 100 people can use it without.

New settings can take from a few minutes to some hours to work.

Then each User connects their Gmail on their own phone, in a [release](#10-release). The app from a pull request cannot do it.

1. In BeSave, open Settings and tap Connect Gmail. Pick the account that gets the emails about your payments. If you picked the wrong one, disconnect Gmail and connect it again.
2. Google warns that it has not verified the app, and may not show its name. Tap Advanced, then the link that goes on to the app, and allow it to view your emails. If there is a box to tick for that, tick it.

If it does not work:

| What you see | What to do |
| --- | --- |
| Google says that the app or the access is blocked | Under Audience, choose Back to testing and add the Gmail address of each User as a test user. Then try again. Google will end the permission every seven days, and each User allows it again with one tap. |
| "Gmail was not connected", with a number or "Developer console" | Compare the package name and the fingerprint of the Android client. Wait an hour after a change. |
| "BeSave could not find out whether your Gmail is still connected" | Without internet, try again later. Tell the developer about anything else after the colon. |
| "Gmail answered 403 accessNotConfigured" | Turn on the Gmail API in the same project as the Android client, and wait a few minutes. |
| "Gmail was not connected." and nothing else | The User went back, or did not tick the permission. Try again. |

### Suggestions

#### 13. Publish the model

BeSave [suggests](../banks/suggestions.md#the-model) with [Basal 2.0 Mini](https://huggingface.co/Remek/basal-2.0-mini-GGUF), which is licensed under Apache 2.0. Phones download it from a GitHub release of its own. This takes 1.2 GB of your disk and is done once:

```sh
curl -L -O https://huggingface.co/Remek/basal-2.0-mini-GGUF/resolve/b6b79ac00da308d93b39c6ca500792ce2ee83a6f/basal-2.0-mini-Q5_K_M.gguf
curl -L -o LICENSE.txt https://www.apache.org/licenses/LICENSE-2.0.txt
echo "9865d535e7497f5195a17292808d50969757ab390a5e8fbda5e9c17a3361f0b5  basal-2.0-mini-Q5_K_M.gguf" | sha256sum --check &&
  gh release create model-basal-2.0-mini basal-2.0-mini-Q5_K_M.gguf LICENSE.txt --repo filip-be/be-save --latest=false \
    --title "Basal 2.0 Mini, the model for Suggestions" \
    --notes "Unchanged from https://huggingface.co/Remek/basal-2.0-mini-GGUF by Remigiusz Kinas, fine-tuned from Bielik-1.5B-v3.0-Instruct by SpeakLeash and ACK Cyfronet AGH. Apache License 2.0. BeSave downloads it by itself."
```

It is not a version of the app: `--latest=false` leaves the newest app as the latest release, and the workflow counts only tags that begin with `v`. Never change or delete the release, because phones may still need it. A new model gets a release with another name.

#### 14. Try the model

In a [release](#10-release) on each phone, open Settings in BeSave and download the model. Then tap Try the model, keep BeSave open, and read off the numbers. Do the same with the drafts on a phone that has Gemini Nano, and with the products in the emails of shops where Gmail is connected.

### If a User gets a code by email instead of Google

Entra sometimes offers an invited Gmail user a code, [also in other directories](https://learn.microsoft.com/en-us/answers/questions/6100044/entra-b2b-workforce-tenant-google-federation-is-co). We don't know why. A sign-up flow fixed it, and Google kept working after the flow was gone:

1. In the Entra admin center, open the User and choose Reset redemption status. Otherwise Entra keeps using the code.
2. Under External Identities > External collaboration settings, turn on "Enable guest self-service sign up via user flows".
3. Under External Identities > User flows, create a flow with Google as the only identity provider you select, and add BeSave under Applications.
4. The User signs in to the app and lands on Google's page.
5. Delete the flow and turn the setting off again. While they are on, strangers can create guest accounts in the directory.

### Later

- Before Google's 2027 rule for apps outside the Play Store reaches Poland, register the application id `io.github.filipbe.besave` and the signing key with Google: through the Play account, or with a free limited distribution account.
- Give Play App Signing the same key, so that the versions from Play and GitHub can replace each other and the sign-in keeps working.

## Rules

- Nothing is deployed or released without the Administrator's approval, and only from `main`.
- GitHub holds no Azure secret.
- The deployment cannot give anyone access to the Ledger. The Administrator does that by hand.

## Out of scope

- Cost alerts. The Administrator sets them up for the whole subscription.

## References

- [Scenarios](onboarding.feature)
- Code: [infra/azure](../../infra/azure) and [the workflows](../../.github/workflows)
- [ADR 0005: Phones sync files in Azure Storage](../adr/0005-phones-sync-files-in-azure-storage.md)
- [ADR 0006: Users sign in as Entra guests](../adr/0006-users-sign-in-as-entra-guests.md)
- [ADR 0009: Read Orders from Gmail, on the phone](../adr/0009-read-orders-from-gmail-on-the-phone.md)
