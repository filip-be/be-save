package io.github.filipbe.besave.access.signin

import android.app.Activity
import java.io.IOException

/** Knows who uses this phone. Every function throws an [IOException] when it cannot do its work. */
interface SignIn {
    /** The name of the User who is signed in, or null. */
    suspend fun currentUser(): String?

    /** Lets the User sign in, and returns their name, or null if they gave up. */
    suspend fun signIn(activity: Activity): String?

    suspend fun signOut()
}

/** The User has to sign in again before the app can reach the Ledger's files. */
class SignInExpiredException(cause: Throwable) : IOException(cause)

/** Signs in without asking anyone, so that debug builds run without Azure. */
class DebugSignIn : SignIn {
    private var user: String? = "Debug"

    override suspend fun currentUser() = user
    override suspend fun signIn(activity: Activity) = "Debug".also { user = it }
    override suspend fun signOut() {
        user = null
    }
}
