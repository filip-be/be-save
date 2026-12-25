package io.github.filipbe.besave

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.filipbe.besave.access.applock.AppLock
import io.github.filipbe.besave.access.applock.PhoneUserCheck
import io.github.filipbe.besave.access.signin.DebugSignIn
import io.github.filipbe.besave.access.signin.MicrosoftSignIn
import io.github.filipbe.besave.ledger.AzureFiles
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.overview.RefundsCountSetting
import java.io.File
import java.time.Duration
import okhttp3.HttpUrl.Companion.toHttpUrl

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setRecentsScreenshotEnabled(false) // Keeps the Ledger out of Android's recent apps view.
        setContent {
            val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colors) {
                Surface {
                    val model = viewModel { beSaveViewModel(applicationContext) }
                    BeSaveApp(
                        model = model,
                        lock = viewModel { AppLockViewModel() }.lock,
                        check = remember { PhoneUserCheck(this) },
                        refundsCount = remember { RefundsCountSetting(this) },
                        onSignIn = { model.signIn(this) },
                    )
                }
            }
        }
    }
}

/** Keeps the lock open while Android recreates the activity, such as when the phone is turned. */
private class AppLockViewModel : ViewModel() {
    val lock = AppLock { Duration.ofMillis(SystemClock.elapsedRealtime()) }
}

private fun beSaveViewModel(context: Context): BeSaveViewModel {
    val phone = PhoneLedger(context.filesDir)
    if (BuildConfig.DEBUG) {
        return BeSaveViewModel(DebugSignIn(), phone, LocalFolder(File(context.filesDir, "remote")))
    }
    val signIn = MicrosoftSignIn(context)
    return BeSaveViewModel(signIn, phone, AzureFiles(BuildConfig.LEDGER_URL.toHttpUrl(), signIn::storageToken))
}
