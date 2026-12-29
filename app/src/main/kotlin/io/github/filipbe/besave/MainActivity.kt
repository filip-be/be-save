package io.github.filipbe.besave

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.filipbe.besave.access.applock.AppLock
import io.github.filipbe.besave.access.applock.PhoneUserCheck
import io.github.filipbe.besave.access.signin.DebugSignIn
import io.github.filipbe.besave.access.signin.MicrosoftSignIn
import io.github.filipbe.besave.banks.BankConnections
import io.github.filipbe.besave.banks.BankKey
import io.github.filipbe.besave.banks.BankRedirect
import io.github.filipbe.besave.banks.Banks
import io.github.filipbe.besave.banks.EnableBanking
import io.github.filipbe.besave.banks.NbpRates
import io.github.filipbe.besave.banks.PublicAddress
import io.github.filipbe.besave.banks.bankToken
import io.github.filipbe.besave.banks.suggesting.BASAL_MINI
import io.github.filipbe.besave.banks.suggesting.LlamaModel
import io.github.filipbe.besave.banks.suggesting.ModelFile
import io.github.filipbe.besave.banks.suggesting.ShopProducts
import io.github.filipbe.besave.banks.suggesting.Suggesting
import io.github.filipbe.besave.banks.suggesting.clientOverWifi
import io.github.filipbe.besave.categories.GeminiNano
import io.github.filipbe.besave.ledger.AzureFiles
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.orders.Gmail
import io.github.filipbe.besave.orders.GoogleGmailAccess
import io.github.filipbe.besave.orders.OrderSearch
import io.github.filipbe.besave.overview.RefundsCountSetting
import io.github.filipbe.besave.settings.triallog.RecordedModel
import io.github.filipbe.besave.settings.triallog.TrialLog
import java.io.File
import java.time.Duration
import java.time.Instant
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

class MainActivity : ComponentActivity() {
    private val model by viewModels<BeSaveViewModel> {
        viewModelFactory { initializer { beSaveViewModel(applicationContext) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setRecentsScreenshotEnabled(false) // Keeps the Ledger out of Android's recent apps view.
        receive(intent)
        setContent {
            BeSaveTheme {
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receive(intent)
    }

    /** Takes the User back from the bank's page. Anyone can send this, so it counts only with the state of a pending login. */
    private fun receive(intent: Intent) {
        val redirect = intent.data?.takeIf { it.isHierarchical } ?: return
        model.bankRedirect = BankRedirect(
            state = redirect.getQueryParameter("state"),
            code = redirect.getQueryParameter("code"),
            error = redirect.getQueryParameter("error"),
            errorDescription = redirect.getQueryParameter("error_description"),
        )
    }
}

/** Keeps the lock open while Android recreates the activity, such as when the phone is turned. */
private class AppLockViewModel : ViewModel() {
    val lock = AppLock { Duration.ofMillis(SystemClock.elapsedRealtime()) }
}

private fun beSaveViewModel(context: Context): BeSaveViewModel {
    TrialLog.open(context)
    val phone = PhoneLedger(context.filesDir)
    val banks = banks(context.filesDir)
    val gmail = Gmail(context.filesDir, GoogleGmailAccess(context), "https://gmail.googleapis.com".toHttpUrl())
    val orderSearch = OrderSearch(context.filesDir, phone, gmail)
    val modelFile = ModelFile(File(context.filesDir, "model"), BASAL_MINI) { mayCost -> if (mayCost) OkHttpClient() else clientOverWifi(context) }
    val model = RecordedModel(LlamaModel(modelFile.file))
    val shopProducts = ShopProducts(context.filesDir, phone, orderSearch, model)
    val suggesting = Suggesting(context.filesDir, phone, modelFile, model, shopProducts)
    if (BuildConfig.DEBUG) {
        return BeSaveViewModel(DebugSignIn(), phone, LocalFolder(File(context.filesDir, "remote")), banks, gmail, orderSearch, modelFile, model, shopProducts, suggesting, GeminiNano())
    }
    val signIn = MicrosoftSignIn(context)
    return BeSaveViewModel(signIn, phone, AzureFiles(BuildConfig.LEDGER_URL.toHttpUrl(), signIn::storageToken), banks, gmail, orderSearch, modelFile, model, shopProducts, suggesting, GeminiNano())
}

private fun banks(folder: File): Banks {
    val connections = BankConnections(folder)
    val key = BankKey()
    val enableBanking = EnableBanking("https://api.enablebanking.com".toHttpUrl()) {
        bankToken(connections.access.applicationId!!, Instant.now(), key::sign)
    }
    return Banks(
        connections = connections,
        bank = enableBanking,
        rates = NbpRates("https://api.nbp.pl".toHttpUrl()),
        publicAddress = PublicAddress("https://checkip.amazonaws.com".toHttpUrl()),
        certificate = key::certificate,
    )
}
