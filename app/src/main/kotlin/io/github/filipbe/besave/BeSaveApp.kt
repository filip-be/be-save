package io.github.filipbe.besave

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.filipbe.besave.access.applock.AppLock
import io.github.filipbe.besave.access.applock.LockScreen
import io.github.filipbe.besave.access.applock.UserCheck
import io.github.filipbe.besave.access.signin.SignInScreen
import io.github.filipbe.besave.access.signin.SignInState
import io.github.filipbe.besave.categories.LocalKindsOfShops
import io.github.filipbe.besave.categories.LocalTextWriter
import io.github.filipbe.besave.ledger.syncing.connections
import io.github.filipbe.besave.overview.RefundsCountSetting
import java.time.LocalDate

/** Chooses between signing in, unlocking and the Ledger, and keeps syncing while the app is open. */
@Composable
fun BeSaveApp(
    model: BeSaveViewModel,
    lock: AppLock,
    check: UserCheck,
    refundsCount: RefundsCountSetting,
    onSignIn: () -> Unit,
    today: () -> LocalDate = LocalDate::now,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.sync()
            connections(context).collect { model.sync() }
        }
    }
    LifecycleStartEffect(lock) {
        lock.onBackInSight()
        onStopOrDispose { lock.onOutOfSight() }
    }

    // Keeps a half-filled form while the app is locked.
    val states = rememberSaveableStateHolder()
    val signedIn = model.signInState as? SignInState.SignedIn
    when {
        signedIn == null || !model.hasLedger ->
            SignInScreen(model.signInState, model.syncState, onSignIn, model::signOut, model::sync)

        lock.locked -> LockScreen(check, lock::unlock)

        else -> states.SaveableStateProvider("ledger") {
            CompositionLocalProvider(LocalKindsOfShops provides model::kindsOfShopsFor, LocalTextWriter provides model.textWriter) {
                LedgerScreens(model, signedIn.user, refundsCount, onSignIn, today)
            }
        }
    }
}

/** The phone's own colors, light or dark. */
@Composable
fun BeSaveTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    MaterialTheme(colors) { Surface(content = content) }
}
