package io.github.filipbe.besave

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import io.github.filipbe.besave.access.applock.AppLock
import io.github.filipbe.besave.access.applock.UserCheck
import io.github.filipbe.besave.access.signin.SignIn
import io.github.filipbe.besave.banks.suggesting.BASAL_MINI
import io.github.filipbe.besave.banks.suggesting.ModelFile
import io.github.filipbe.besave.banks.suggesting.ShopProducts
import io.github.filipbe.besave.banks.suggesting.Suggesting
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.LocalFolder
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.RemoteFiles
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.overview.RefundsCountSetting
import io.github.filipbe.besave.orders.OrderSearch
import io.github.filipbe.besave.settings.triallog.RecordedModel
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.format
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The whole app with a folder in place of Azure, and what a User can do with it. */
@RunWith(RobolectricTestRunner::class)
abstract class WholeAppTest {
    @get:Rule
    val folder = TemporaryFolder()

    @get:Rule
    val screen = createAndroidComposeRule<ComponentActivity>()

    protected val today = LocalDate.now()
    protected val yesterday = today.minusDays(1)
    protected val remote by lazy { SwitchableFiles(LocalFolder(folder.newFolder())) }
    protected val phoneFolder by lazy { folder.newFolder() }
    protected val signIn = FakeSignIn("Anna")
    protected val check = FakeUserCheck()
    protected var now = Duration.ZERO
    protected var calendar = today
    protected val lock = AppLock { now }

    protected val banks = FakeBanks()
    protected val gmail = FakeGmail()
    protected val decisionModel = FakeModel()
    protected val textWriter = FakeTextWriter()
    protected lateinit var model: BeSaveViewModel

    /** The page that the app opened last. */
    protected var openPage: String? = null
    private val browser = object : UriHandler {
        override fun openUri(uri: String) {
            openPage = uri
        }
    }

    @After
    fun closeServers() {
        banks.close()
        gmail.close()
    }

    /** The phone has no Wi-Fi, and nobody answers here. */
    private val mobileNetwork = OkHttpClient.Builder().addInterceptor { throw IOException("Nobody answers") }.build()

    private var starts by mutableIntStateOf(0)

    @OptIn(ExperimentalMaterial3Api::class)
    protected fun open() {
        screen.setContent {
            key(starts) {
                val model = remember {
                    val phone = PhoneLedger(phoneFolder)
                    val mailbox = gmail.on(phoneFolder)
                    val orderSearch = OrderSearch(phoneFolder, phone, mailbox)
                    val modelFile = ModelFile(File(phoneFolder, "model"), BASAL_MINI, Dispatchers.Unconfined) { mayCost -> mobileNetwork.takeIf { mayCost } }
                    val decisionModel = RecordedModel(decisionModel)
                    val shopProducts = ShopProducts(phoneFolder, phone, orderSearch, decisionModel)
                    val suggesting = Suggesting(phoneFolder, phone, modelFile, decisionModel, shopProducts)
                    BeSaveViewModel(signIn, phone, remote, banks.on(phoneFolder), mailbox, orderSearch, modelFile, decisionModel, shopProducts, suggesting, textWriter, Dispatchers.Unconfined).also { model = it }
                }
                BeSaveTheme {
                    // Android animates ripples in real time, which would make each screenshot different.
                    CompositionLocalProvider(LocalRippleConfiguration provides null, LocalUriHandler provides browser) {
                        BeSaveApp(
                            model = model,
                            lock = lock,
                            check = check,
                            refundsCount = remember { RefundsCountSetting(screen.activity) },
                            onSignIn = { model.signIn(screen.activity) },
                            today = { calendar },
                        )
                    }
                }
            }
        }
    }

    /** As if the phone had downloaded it. */
    protected fun haveModel() = File(phoneFolder, "model").run {
        mkdirs()
        File(this, "model.gguf").writeText("A stand-in")
    }

    protected fun openAgain() {
        starts++
        screen.waitForIdle()
    }

    protected fun leaveFor(time: Duration) {
        screen.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        now += time
        screen.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        screen.waitForIdle()
    }

    /** At a Merchant that BeSave knows from the start, so that the Expense is all that is new. */
    protected fun addExpense(amount: String) {
        tap("Add Expense")
        fill("Amount in PLN", amount)
        pickMerchant("Allegro")
        pickCategory("Paliwo")
        tap("Save")
        tap("Transactions")
    }

    protected fun signOut() {
        screen.onNodeWithContentDescription("More").performClick()
        tap("Sign out")
    }

    /** Taps the last match, because titles come before buttons and lists. */
    protected fun tap(text: String) {
        val matches = screen.onAllNodesWithText(text)
        matches[matches.fetchSemanticsNodes().size - 1].performClick()
        screen.waitForIdle()
    }

    protected fun fill(label: String, text: String) =
        screen.onNode(hasText(label) and hasSetTextAction()).performTextReplacement(text)

    /** For a label that several fields have. */
    protected fun fill(label: String, current: String, text: String) =
        screen.onNode(hasText(label) and hasText(current) and hasSetTextAction()).performTextReplacement(text)

    protected fun pickMerchant(name: String) {
        tap("Merchant")
        tap(name)
        see("Merchant: $name")
    }

    /** Adds a Merchant from the list that a form shows. */
    protected fun addMerchant(name: String) {
        tap("Merchant")
        addMerchantToList(name)
    }

    protected fun addMerchantToList(name: String) {
        fill("Search or add", name)
        tap("Add “$name”")
        see("Merchant: $name")
    }

    /** Adds a Payer from the list that a form shows. */
    protected fun addPayer(name: String) {
        tap("Payer")
        fill("Search or add", name)
        tap("Add “$name”")
        see("Payer: $name")
    }

    protected fun pickCategory(name: String) {
        tap("Category")
        tap(name)
        see("Category: $name")
    }

    /** Adds a Category from the list that a form shows. */
    protected fun pickNewCategory(name: String, group: String) {
        tap("Category")
        addCategoryTo(group, name)
        see("Category: $name")
    }

    protected fun addCategoryTo(group: String, name: String) {
        screen.onNodeWithContentDescription("Add a Category to $group").performClick()
        fill("Name", name)
        tap("Save")
    }

    protected fun openSettings() {
        screen.onNodeWithContentDescription("More").performClick()
        tap("Settings")
    }

    protected fun goBack() = screen.onNodeWithContentDescription("Back").performClick()

    protected fun pickDate(from: LocalDate, to: LocalDate) {
        tap("Date: ${from.format()}")
        screen.onNodeWithContentDescription("Switch to text input mode").performClick()
        val digits = "%02d%02d%d".format(to.monthValue, to.dayOfMonth, to.year)
        screen.onNode(hasSetTextAction() and hasText("Date", substring = true)).performTextReplacement(digits)
        tap("OK")
        see("Date: ${to.format()}")
    }

    protected fun see(text: String) {
        screen.waitForIdle()
        assertTrue("\"$text\" is not on the screen", screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty())
    }

    protected fun seePart(text: String) = screen.onNodeWithText(text, substring = true).assertExists()

    protected fun seeNothingFromTheLedger() {
        for (text in listOf("Overview", "Total")) screen.onNodeWithText(text).assertDoesNotExist()
        screen.onAllNodesWithText("PLN", substring = true).assertCountEquals(0)
    }

    protected fun otherUserAdds(vararg versions: Dated) = otherUserAdds(ledgerWith(versions.asList()))

    protected fun otherUserAdds(versions: Ledger) = runBlocking {
        val phone = PhoneLedger(folder.newFolder())
        phone.add(versions)
        sync(phone, remote)
    }

    protected fun ledgerOnOtherPhone() = runBlocking {
        val phone = PhoneLedger(folder.newFolder())
        sync(phone, remote)
        phone.ledger
    }

    protected fun expensesOnOtherPhone() = ledgerOnOtherPhone().expenses.values

    protected fun refundsOnOtherPhone() = ledgerOnOtherPhone().refunds.values

    protected fun incomesOnOtherPhone() = ledgerOnOtherPhone().incomes.values
}

class FakeSignIn(var user: String?) : SignIn {
    var failure: IOException? = null

    override suspend fun currentUser() = user
    override suspend fun signIn(activity: Activity): String {
        failure?.let { throw it }
        return "Anna".also { user = it }
    }

    override suspend fun signOut() {
        user = null
    }
}

class FakeUserCheck : UserCheck {
    var screenLock = true
    var passes = true
    var asked = 0

    override fun hasScreenLock() = screenLock
    override suspend fun passes() = passes.also { asked++ }
}

/** Fails with [failure] while it is set, and answers only after [delay]. */
class SwitchableFiles(private val files: RemoteFiles) : RemoteFiles by files {
    var failure: IOException? = null

    var delay: CompletableDeferred<Unit>? = null

    override suspend fun list(): Map<String, String> {
        delay?.await()
        failure?.let { throw it }
        return files.list()
    }
}
