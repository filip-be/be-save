package io.github.filipbe.besave.ledger.syncing

/** How the latest sync went. */
sealed interface SyncState {
    data object Syncing : SyncState
    data object Done : SyncState
    data object NoConnection : SyncState
    data object SignInExpired : SyncState
    data object Refused : SyncState
    data object UpdateNeeded : SyncState
    data class Failed(val problem: String) : SyncState
}
