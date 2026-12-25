package io.github.filipbe.besave.access.applock

import android.app.admin.DevicePolicyManager
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import io.github.filipbe.besave.R

/** Stands in for the Ledger while the app is locked. Asks right away, and again on every tap. */
@Composable
fun LockScreen(check: UserCheck, onUnlock: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var hasScreenLock by remember { mutableStateOf(check.hasScreenLock()) }
    var attempt by remember { mutableIntStateOf(0) }

    // The User may come back from the settings, where they set up a screen lock.
    LifecycleResumeEffect(check) {
        hasScreenLock = check.hasScreenLock()
        onPauseOrDispose {}
    }
    LaunchedEffect(hasScreenLock, attempt) {
        lifecycle.withResumed {}
        if (hasScreenLock && check.passes()) onUnlock()
    }

    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.locked), style = MaterialTheme.typography.headlineMedium)
        if (hasScreenLock) {
            Button({ attempt++ }) { Text(stringResource(R.string.unlock)) }
        } else {
            Text(stringResource(R.string.needs_screen_lock), textAlign = TextAlign.Center)
            Button({ context.startActivity(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD)) }) {
                Text(stringResource(R.string.set_up_screen_lock))
            }
        }
    }
}
