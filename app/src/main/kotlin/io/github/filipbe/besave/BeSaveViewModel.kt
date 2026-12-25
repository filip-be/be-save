package io.github.filipbe.besave

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.filipbe.besave.access.signin.SignIn
import io.github.filipbe.besave.access.signin.SignInExpiredException
import io.github.filipbe.besave.access.signin.SignInState
import io.github.filipbe.besave.ledger.AccessRefusedException
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.RemoteFiles
import io.github.filipbe.besave.ledger.UpdateNeededException
import io.github.filipbe.besave.ledger.syncing.SyncState
import io.github.filipbe.besave.ledger.syncing.sync
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Connects the sign-in, the Ledger on this phone and the remote files. */
class BeSaveViewModel(
    private val signIn: SignIn,
    private val phone: PhoneLedger,
    private val remote: RemoteFiles,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    var signInState by mutableStateOf<SignInState>(SignInState.Loading)
        private set

    var syncState by mutableStateOf<SyncState>(SyncState.Syncing)
        private set

    val ledger get() = phone.ledger

    /** How many changes only this phone has. */
    val waiting get() = phone.waiting.size

    /** The Ledger can be shown only after its first download. */
    val hasLedger get() = phone.synced.isNotEmpty()

    /** Held by each sync and by signing out, so that a late sync cannot bring the Ledger back. */
    private val syncing = Mutex()

    init {
        viewModelScope.launch {
            withContext(io) { phone.open() }
            enterAs { signIn.currentUser() }
        }
    }

    fun signIn(activity: Activity) {
        viewModelScope.launch { enterAs { signIn.signIn(activity) ?: signIn.currentUser() } }
    }

    private suspend fun enterAs(findUser: suspend () -> String?) {
        try {
            val user = findUser()
            signInState = if (user == null) SignInState.SignedOut() else SignInState.SignedIn(user)
            sync()
        } catch (e: IOException) {
            // If signing in again fails, the User stays signed in and keeps using the Ledger on the phone.
            if (signInState !is SignInState.SignedIn) signInState = SignInState.SignedOut(e.message.orEmpty())
        }
    }

    /** Removes the Ledger from the phone, including changes that have not synced. */
    fun signOut() {
        // Hides the Ledger at once, so that nobody adds to it while a slow sync ends.
        signInState = SignInState.Loading
        viewModelScope.launch {
            syncing.withLock {
                withContext(io) { phone.clear() }
                signInState = try {
                    signIn.signOut()
                    SignInState.SignedOut()
                } catch (e: IOException) {
                    SignInState.SignedOut(e.message.orEmpty())
                }
            }
        }
    }

    /** Saves a change on the phone, and then syncs it. */
    fun save(change: Ledger.(user: String, now: Instant) -> Ledger) {
        val user = (signInState as SignInState.SignedIn).user
        phone.add(ledger.change(user, Instant.now()))
        sync()
    }

    fun sync() {
        viewModelScope.launch {
            syncing.withLock {
                if (signInState !is SignInState.SignedIn) return@launch
                syncState = SyncState.Syncing
                syncState = try {
                    withContext(io) { sync(phone, remote) }
                    SyncState.Done
                } catch (_: NoConnectionException) {
                    SyncState.NoConnection
                } catch (_: AccessRefusedException) {
                    SyncState.Refused
                } catch (_: SignInExpiredException) {
                    SyncState.SignInExpired
                } catch (_: UpdateNeededException) {
                    SyncState.UpdateNeeded
                } catch (e: IOException) {
                    SyncState.Failed(e.message.orEmpty())
                }
            }
        }
    }
}
