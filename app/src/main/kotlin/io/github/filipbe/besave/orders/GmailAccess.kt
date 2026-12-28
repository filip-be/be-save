package io.github.filipbe.besave.orders

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil.GOOGLE_ACCOUNT_TYPE
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationRequest.Prompt.SELECT_ACCOUNT
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes.CANCELED
import com.google.android.gms.common.api.CommonStatusCodes.NETWORK_ERROR
import com.google.android.gms.common.api.Scope
import io.github.filipbe.besave.ledger.NoConnectionException
import java.io.IOException
import kotlinx.coroutines.tasks.await

private const val READ_MAIL = "https://www.googleapis.com/auth/gmail.readonly"

/** Asks Google whether BeSave may read the User's mail. Every function throws an [IOException] when it cannot do its work. */
interface GmailAccess {
    /** Opens the mailbox for up to an hour. Null if the User has to allow it first, or again. */
    suspend fun token(): String?

    /** Google's page where the User picks an account and allows it, or null if Google has nothing to ask. */
    suspend fun page(): PendingIntent?

    /** Whether the User allowed it on that page. */
    fun isAllowed(answer: Intent?): Boolean

    /** Lets the next [token] be a new one. */
    suspend fun forget(token: String)

    /** Ends the permission for the account with this [address]. */
    suspend fun revoke(address: String)
}

/** Google Play services keep the permission and the tokens. They know BeSave by its id and signing certificate. */
class GoogleGmailAccess(context: Context) : GmailAccess {
    private val client = Identity.getAuthorizationClient(context)

    override suspend fun token() = reachGoogle { client.authorize(request().build()).await() }
        .takeIf { !it.hasResolution() && it.isAllowed }?.accessToken

    override suspend fun page() = reachGoogle { client.authorize(request().setPrompt(SELECT_ACCOUNT).build()).await() }.pendingIntent

    override fun isAllowed(answer: Intent?): Boolean {
        if (answer == null) return false
        return try {
            client.getAuthorizationResultFromIntent(answer).isAllowed
        } catch (e: ApiException) {
            if (e.statusCode == CANCELED) false else throw e.toIOException()
        }
    }

    override suspend fun forget(token: String) {
        reachGoogle { client.clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
    }

    override suspend fun revoke(address: String) {
        val request = RevokeAccessRequest.builder().setAccount(Account(address, GOOGLE_ACCOUNT_TYPE)).setScopes(listOf(Scope(READ_MAIL)))
        reachGoogle { client.revokeAccess(request.build()).await() }
    }

    private fun request() = AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(READ_MAIL)))
}

/** On Google's page, the User can go on without ticking the permission. */
private val AuthorizationResult.isAllowed get() = READ_MAIL in grantedScopes

private suspend fun <T> reachGoogle(work: suspend () -> T): T = try {
    work()
} catch (e: ApiException) {
    throw e.toIOException()
}

private fun ApiException.toIOException() = if (statusCode == NETWORK_ERROR) NoConnectionException(this) else IOException(message, this)

/** Google does not know the debug app, because it has another id and another signature with each build of CI. */
class DebugAppException : IOException("Google does not know the debug app")

class DebugGmailAccess : GmailAccess {
    override suspend fun token() = null
    override suspend fun page() = throw DebugAppException()
    override fun isAllowed(answer: Intent?) = false
    override suspend fun forget(token: String) {}
    override suspend fun revoke(address: String) {}
}
