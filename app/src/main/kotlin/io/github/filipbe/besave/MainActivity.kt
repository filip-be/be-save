package io.github.filipbe.besave

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.filipbe.besave.access.signin.DebugSignIn
import io.github.filipbe.besave.access.signin.MicrosoftSignIn
import io.github.filipbe.besave.access.signin.SignInScreen
import io.github.filipbe.besave.access.signin.SignInViewModel
import io.github.filipbe.besave.ledger.AzureFiles
import io.github.filipbe.besave.ledger.LocalFolder
import java.io.File
import okhttp3.HttpUrl.Companion.toHttpUrl

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            MaterialTheme(colors) {
                Surface {
                    val model = viewModel { signInViewModel(applicationContext) }
                    SignInScreen(
                        state = model.state,
                        onSignIn = { model.signIn(this) },
                        onSignOut = model::signOut,
                        onCheckAgain = model::checkAgain,
                    )
                }
            }
        }
    }
}

private fun signInViewModel(context: Context): SignInViewModel {
    if (BuildConfig.DEBUG) {
        return SignInViewModel(DebugSignIn(), LocalFolder(File(context.filesDir, "remote")))
    }
    val signIn = MicrosoftSignIn(context)
    return SignInViewModel(signIn, AzureFiles(BuildConfig.LEDGER_URL.toHttpUrl(), signIn::storageToken))
}
