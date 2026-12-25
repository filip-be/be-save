package io.github.filipbe.besave.access.signin

import android.app.Activity
import android.content.Context
import android.net.Uri
import com.microsoft.identity.client.AcquireTokenParameters
import com.microsoft.identity.client.AcquireTokenSilentParameters
import com.microsoft.identity.client.AuthenticationCallback
import com.microsoft.identity.client.IAccount
import com.microsoft.identity.client.IAuthenticationResult
import com.microsoft.identity.client.ISingleAccountPublicClientApplication
import com.microsoft.identity.client.PublicClientApplication
import com.microsoft.identity.client.exception.MsalClientException
import com.microsoft.identity.client.exception.MsalException
import com.microsoft.identity.client.exception.MsalUiRequiredException
import io.github.filipbe.besave.BuildConfig
import io.github.filipbe.besave.ledger.NoConnectionException
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

private const val AUTHORITY = "https://login.microsoftonline.com/${BuildConfig.ENTRA_DIRECTORY_ID}"
private val SCOPES = listOf("https://storage.azure.com/user_impersonation")

private val NO_CONNECTION = setOf(MsalClientException.DEVICE_NETWORK_NOT_AVAILABLE, MsalClientException.IO_ERROR)

/** Users are guests in our Microsoft Entra directory, which sends them to Google to sign in. */
class MicrosoftSignIn(private val context: Context) : SignIn {

    private val msal: ISingleAccountPublicClientApplication by lazy {
        val config = File(context.cacheDir, "msal.json")
        config.writeText(configuration())
        PublicClientApplication.createSingleAccountPublicClientApplication(context, config)
    }

    override suspend fun currentUser() = inBackground { msal.currentAccount.currentAccount?.name }

    override suspend fun signIn(activity: Activity): String? {
        val earlierAccount = inBackground { msal.currentAccount.currentAccount }
        return suspendCancellableCoroutine { continuation ->
            val callback = object : AuthenticationCallback {
                override fun onSuccess(result: IAuthenticationResult) = continuation.resume(result.account.name)
                override fun onError(error: MsalException) = continuation.resumeWithException(IOException(error.message, error))
                override fun onCancel() = continuation.resume(null)
            }
            msal.acquireToken(
                AcquireTokenParameters.Builder()
                    .startAuthorizationFromActivity(activity)
                    .withScopes(SCOPES)
                    .withDomainHint("google.com")
                    .forAccount(earlierAccount)
                    .withCallback(callback)
                    .build()
            )
        }
    }

    override suspend fun signOut() {
        inBackground { msal.signOut() }
    }

    /** A token that opens the Ledger's files. MSAL renews it when needed. */
    suspend fun storageToken(): String = inBackground {
        val request = AcquireTokenSilentParameters.Builder()
            .forAccount(msal.currentAccount.currentAccount)
            .fromAuthority(AUTHORITY)
            .withScopes(SCOPES)
            .build()
        msal.acquireTokenSilent(request).accessToken
    }

    private suspend fun <T> inBackground(work: () -> T): T = withContext(Dispatchers.IO) {
        try {
            work()
        } catch (e: MsalUiRequiredException) {
            throw SignInExpiredException(e)
        } catch (e: MsalException) {
            if (e.errorCode in NO_CONNECTION) throw NoConnectionException(e)
            throw IOException(e.message, e)
        }
    }

    /** No broker, because the broker is Microsoft Authenticator. */
    private fun configuration() = """
        {
          "client_id": "${BuildConfig.ENTRA_APP_ID}",
          "redirect_uri": "msauth://${context.packageName}/${Uri.encode(BuildConfig.SIGNATURE_HASH)}",
          "broker_redirect_uri_registered": false,
          "authorization_user_agent": "BROWSER",
          "account_mode": "SINGLE",
          "authorities": [{ "type": "AAD", "authority_url": "$AUTHORITY", "default": true }]
        }
    """.trimIndent()
}

private val IAccount.name get() = claims?.get("name") as? String ?: username
