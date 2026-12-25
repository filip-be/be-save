package io.github.filipbe.besave.access.signin

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.filipbe.besave.ledger.AccessRefusedException
import io.github.filipbe.besave.ledger.RemoteFiles
import java.io.IOException
import kotlinx.coroutines.launch

sealed interface SignInState {
    data object Loading : SignInState
    data class SignedOut(val problem: String? = null) : SignInState
    data class SignedIn(val user: String, val access: Access) : SignInState
}

sealed interface Access {
    data object Checking : Access
    data object Allowed : Access
    data object Refused : Access
    data object SignInExpired : Access
    data class Failed(val problem: String) : Access
}

class SignInViewModel(private val signIn: SignIn, private val files: RemoteFiles) : ViewModel() {

    var state by mutableStateOf<SignInState>(SignInState.Loading)
        private set

    init {
        enterAs { signIn.currentUser() }
    }

    fun signIn(activity: Activity) = enterAs { signIn.signIn(activity) ?: signIn.currentUser() }

    fun checkAgain(user: String) = enterAs { user }

    fun signOut() = enterAs {
        signIn.signOut()
        null
    }

    private fun enterAs(findUser: suspend () -> String?) {
        viewModelScope.launch {
            try {
                val user = findUser()
                if (user == null) {
                    state = SignInState.SignedOut()
                } else {
                    state = SignInState.SignedIn(user, Access.Checking)
                    state = SignInState.SignedIn(user, access())
                }
            } catch (e: IOException) {
                state = SignInState.SignedOut(e.message.orEmpty())
            }
        }
    }

    private suspend fun access() = try {
        checkAccess(files)
        Access.Allowed
    } catch (_: AccessRefusedException) {
        Access.Refused
    } catch (_: SignInExpiredException) {
        Access.SignInExpired
    } catch (e: IOException) {
        Access.Failed(e.message.orEmpty())
    }
}
