package io.github.filipbe.besave.access.signin

sealed interface SignInState {
    data object Loading : SignInState
    data class SignedOut(val problem: String? = null) : SignInState
    data class SignedIn(val user: String) : SignInState
}
