package io.github.filipbe.besave

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.filipbe.besave.access.signin.SignIn
import io.github.filipbe.besave.access.signin.SignInExpiredException
import io.github.filipbe.besave.access.signin.SignInState
import io.github.filipbe.besave.banks.Bank
import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.banks.BankProblem
import io.github.filipbe.besave.banks.BankRedirect
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.Banks
import io.github.filipbe.besave.banks.PendingLogin
import io.github.filipbe.besave.banks.bankaccounts.AccountChoice
import io.github.filipbe.besave.banks.bankaccounts.nameBankAccount
import io.github.filipbe.besave.banks.hasImports
import io.github.filipbe.besave.banks.isImportDue
import io.github.filipbe.besave.banks.startOn
import io.github.filipbe.besave.banks.suggesting.DecisionModel
import io.github.filipbe.besave.banks.suggesting.ModelFile
import io.github.filipbe.besave.banks.suggesting.ModelState
import io.github.filipbe.besave.banks.suggesting.ShopProducts
import io.github.filipbe.besave.banks.suggesting.Suggesting
import io.github.filipbe.besave.banks.suggesting.Suggestion
import io.github.filipbe.besave.banks.suggesting.accept
import io.github.filipbe.besave.banks.suggesting.findSuggestions
import io.github.filipbe.besave.banks.suggesting.kindsOfShopsFor
import io.github.filipbe.besave.categories.TextWriter
import io.github.filipbe.besave.ledger.AccessRefusedException
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.NoConnectionException
import io.github.filipbe.besave.ledger.PhoneLedger
import io.github.filipbe.besave.ledger.RemoteFiles
import io.github.filipbe.besave.ledger.UpdateNeededException
import io.github.filipbe.besave.ledger.syncing.SyncState
import io.github.filipbe.besave.ledger.syncing.sync
import io.github.filipbe.besave.orders.FoundEmail
import io.github.filipbe.besave.orders.Gmail
import io.github.filipbe.besave.orders.GmailNotAllowedException
import io.github.filipbe.besave.orders.GmailProblem
import io.github.filipbe.besave.orders.GmailState
import io.github.filipbe.besave.orders.OrderSearch
import io.github.filipbe.besave.settings.triallog.TrialLog
import io.github.filipbe.besave.settings.triallog.Work
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Connects the sign-in, the Ledger on this phone, the remote files, the banks, Gmail and the model. */
class BeSaveViewModel(
    private val signIn: SignIn,
    private val phone: PhoneLedger,
    private val remote: RemoteFiles,
    val banks: Banks,
    val gmail: Gmail,
    val orderSearch: OrderSearch,
    val modelFile: ModelFile,
    private val decisionModel: DecisionModel,
    val shopProducts: ShopProducts,
    val suggesting: Suggesting,
    val textWriter: TextWriter,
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

    /** Whether BeSave talks to a bank right now. */
    var reachingBanks by mutableStateOf(false)
        private set

    /** Why the last thing BeSave did with the banks did not work, or null if it did. */
    var bankProblem by mutableStateOf<BankProblem?>(null)
        private set

    /** The way back from the bank's page, until the app is unlocked and can deal with it. */
    var bankRedirect by mutableStateOf<BankRedirect?>(null)

    /** Holds all work with the banks, which signing out stops, so that it cannot bring anything back either. */
    private val bankScope = viewModelScope + SupervisorJob(viewModelScope.coroutineContext.job)
    private val withBanks = Mutex()

    /** Whether BeSave asks Google about the permission to read Gmail right now. */
    var askingGoogle by mutableStateOf(false)
        private set

    /** Why connecting, checking or disconnecting Gmail did not work, or null if it did. */
    var gmailProblem by mutableStateOf<GmailProblem?>(null)
        private set

    /** Why the last search for Orders stopped, or null if it did not. */
    var searchProblem by mutableStateOf<IOException?>(null)
        private set

    private val withGmail = Mutex()

    /** Holds the searches for Orders. Signing out and disconnecting Gmail stop them. */
    private val searchScope = viewModelScope + SupervisorJob(viewModelScope.coroutineContext.job)
    private val searching = Mutex()

    /** Holds the work of the model, which signing out stops. */
    private val suggestScope = viewModelScope + SupervisorJob(viewModelScope.coroutineContext.job)
    private val askingModel = Mutex()

    init {
        viewModelScope.launch {
            withContext(io) {
                phone.open()
                banks.open()
                gmail.open()
                orderSearch.open()
                modelFile.open()
                shopProducts.open()
                suggesting.open()
            }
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

    /** Ends the Bank Connections and the one to Gmail, and removes the Ledger from the phone, including changes that have not synced. */
    fun signOut() {
        TrialLog.signOut()
        // Hides the Ledger at once, so that nobody adds to it while a slow sync ends.
        signInState = SignInState.Loading
        viewModelScope.launch {
            for (scope in listOf(bankScope, searchScope, suggestScope)) scope.stopAll()
            bankProblem = null
            gmailProblem = null
            searchProblem = null
            syncing.withLock {
                withContext(io) {
                    phone.clear()
                    banks.disconnect()
                    orderSearch.clear()
                    shopProducts.clear()
                    suggesting.clear()
                }
                try {
                    gmail.disconnect()
                } catch (_: IOException) {
                    // The User can still end the permission in their Google Account.
                }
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
        phone.add(ledger.change(user, Instant.now()).also { TrialLog.saved(ledger, it) })
        sync()
    }

    fun sync() {
        viewModelScope.launch {
            syncNow()
            suggest() // Another phone may have imported something, or changed a Category.
        }
    }

    private suspend fun syncNow(): Unit = syncing.withLock {
        if (signInState !is SignInState.SignedIn) return
        syncState = SyncState.Syncing
        syncState = try {
            withContext(io) { TrialLog.timed(Work.Sync) { sync(phone, remote) } }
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

    // ---- Banks

    /** Imports what is new at the banks, unless that happened a short while ago. */
    fun import() = reachBanks { if (banks.access.isImportDue(Instant.now())) importNow() else findOrders() }

    /** Syncs, and imports if the User has any banks. */
    fun refresh() = if (banks.access.hasImports(Instant.now())) {
        reachBanks { importNow() }
    } else {
        sync()
        findOrders(again = true)
    }

    /** Syncs first, so that Users who share a Bank Account don't decide the same things twice. */
    private suspend fun importNow() {
        syncNow()
        if (syncState != SyncState.Done) return
        val failures = withContext(io) { TrialLog.timed(Work.Import) { banks.import(phone, Instant.now(), LocalDate.now()) } }
        bankProblem = BankProblem.NotImported(failures).takeIf { failures.isNotEmpty() }
        syncNow()
        findOrders(again = true)
    }

    /** Asks the banks for the names that they left out in [month]. */
    fun getNames(month: YearMonth) = reachBanks { getNamesNow(month) }

    private suspend fun getNamesNow(month: YearMonth) {
        bankProblem = withContext(io) { banks.getNames(phone, month, Instant.now()) }
        syncNow()
        findOrders()
    }

    /** Opens the bank's page in the browser, which later brings the User back with a [bankRedirect]. */
    fun logInToBank(name: String, renews: String? = null, namesOf: YearMonth? = null, openPage: (String) -> Unit) = reachBanks {
        connecting(name) { openPage(withContext(io) { banks.startLogin(name, Instant.now(), renews, namesOf) }) }
    }

    /** Lets the User choose accounts if the bank is new, and goes on importing if it is not. */
    fun finishBankLogin(login: PendingLogin, redirect: BankRedirect, onNewBank: (BankConnection) -> Unit) = reachBanks {
        TrialLog.bankLogin(redirect)
        connecting(login.bank) {
            val connection = withContext(io) { banks.finishLogin(login, redirect, Instant.now()) }
            when {
                connection == null -> bankProblem = BankProblem.NotConnected(login.bank)
                connection.accounts.any { it.chosen } -> {
                    importNow()
                    if (login.namesOf != null && bankProblem == null) getNamesNow(YearMonth.parse(login.namesOf))
                }
                else -> onNewBank(connection)
            }
        }
    }

    suspend fun findBanks(): List<Bank> = withContext(io) { banks.available() }

    /** Adds the chosen accounts to the Bank Accounts, and imports from them. The first time, the User also chose the Starting Date. */
    fun importFrom(connection: BankConnection, choices: List<AccountChoice>, startsOn: LocalDate?) {
        if (startsOn != null) save { user, now -> startOn(startsOn, user, now) }
        for (choice in choices) {
            val account = connection.accounts.first { it.id == choice.accountId }
            save { user, now -> nameBankAccount(account, connection.bank, choice.name, user, now) }
            banks.startImporting(choice.accountId)
        }
        reachBanks { importNow() }
    }

    /** What is missing since an earlier day is imported at once. */
    fun startOn(day: LocalDate) {
        save { user, now -> startOn(day, user, now) }
        refresh()
    }

    /** What was missed in the meantime is imported at once. */
    fun pauseImports(accountId: String, paused: Boolean) {
        banks.pause(accountId, paused)
        if (!paused) reachBanks { importNow() }
    }

    private suspend fun connecting(bank: String, connect: suspend () -> Unit) {
        bankProblem = null
        try {
            connect()
        } catch (e: IOException) {
            bankProblem = BankProblem.NotConnected(bank, e)
        }
    }

    /** One thing at a time, because each of them changes the Bank Connections. */
    private fun reachBanks(work: suspend () -> Unit) {
        bankScope.launch {
            withBanks.withLock {
                if (signInState !is SignInState.SignedIn) return@launch
                reachingBanks = true
                try {
                    work()
                } finally {
                    reachingBanks = false
                    TrialLog.banks(banks.access, bankProblem)
                }
            }
        }
    }

    // ---- Gmail

    /** Opens Google's page where the User allows BeSave to read Gmail, unless Google has nothing to ask. */
    fun connectGmail(openPage: (PendingIntent) -> Unit) = askGoogle(GmailProblem::NotConnected) {
        val page = gmail.connect()
        if (page == null) findOrders() else openPage(page)
    }

    /** Takes the User back from Google's page. */
    fun finishConnectingGmail(answer: Intent?) = askGoogle(GmailProblem::NotConnected) {
        if (gmail.finishConnecting(answer)) findOrders() else gmailProblem = GmailProblem.NotConnected()
    }

    /** The Orders stay in the Ledger. */
    fun disconnectGmail() = askGoogle(GmailProblem::NotEndedAtGoogle) {
        try {
            gmail.disconnect()
        } finally {
            for (scope in listOf(searchScope, suggestScope)) scope.stopAll()
            searchProblem = null
            withContext(io) {
                orderSearch.clear()
                shopProducts.clear()
            }
            suggest() // About the names alone.
        }
    }

    /** Finds out whether a connected Gmail still answers. */
    fun checkGmail() {
        if (gmail.state != GmailState.NotConnected) askGoogle(GmailProblem::NotChecked) { gmail.check() }
    }

    /** Looks for emails about what waits, once the Ledger has synced. What it finds is synced too, and BeSave makes Suggestions about the rest. */
    private fun findOrders(again: Boolean = false) {
        searchScope.launch {
            searching.withLock {
                val isSynced = syncing.withLock { syncState == SyncState.Done } // Another phone may have found them already.
                if (!isSynced || signInState !is SignInState.SignedIn || gmail.state == GmailState.NotConnected) return@withLock
                val before = ledger
                searchProblem = try {
                    withContext(io) { TrialLog.timed(Work.FindOrders) { orderSearch.run(Instant.now(), again) } }
                    null
                } catch (_: GmailNotAllowedException) {
                    null // The User is asked to allow it again instead.
                } catch (_: NoConnectionException) {
                    null // It goes on the next time.
                } catch (e: IOException) {
                    e
                }
                if (ledger != before) syncNow()
            }
            suggest()
        }
    }

    /** Reads the emails that may be about [bankTransaction], as long as someone looks at them. */
    fun emailsAbout(bankTransaction: BankTransaction): Flow<FoundEmail> = orderSearch.emailsAbout(bankTransaction).flowOn(io)

    private fun askGoogle(problem: (IOException) -> GmailProblem, work: suspend () -> Unit) {
        viewModelScope.launch {
            withGmail.withLock {
                askingGoogle = true
                gmailProblem = null
                try {
                    work()
                } catch (e: IOException) {
                    gmailProblem = problem(e)
                } finally {
                    askingGoogle = false
                    TrialLog.gmail(gmail.state, gmailProblem)
                }
            }
        }
    }

    // ---- The model

    fun downloadModel(mayCost: Boolean = false) {
        viewModelScope.launch {
            TrialLog.timed(Work.DownloadModel) { modelFile.download(mayCost) }
            TrialLog.model(modelFile.state)
            suggest()
        }
    }

    /** Asks the model about what waits, in the background and as long as anything is left to ask. */
    private fun suggest() {
        suggestScope.launch {
            askingModel.withLock {
                if (signInState is SignInState.SignedIn) withContext(io) { suggesting.run() }
                if (TrialLog.isOn) TrialLog.waiting(ledger, findSuggestions().values)
            }
        }
    }

    /** What BeSave suggests about what waits now, by the ids of the Reviews. */
    suspend fun findSuggestions(): Map<String, Suggestion> = withContext(io) { ledger.findSuggestions(suggesting.answers, shopProducts.items()).also { TrialLog.shown(ledger, suggesting.answers, it) } }

    /** Saves the Suggestions that a User has [seen] and agreed to. Many of them take a moment. */
    fun accept(seen: List<Suggestion>) {
        val user = (signInState as SignInState.SignedIn).user
        viewModelScope.launch {
            withContext(io) { phone.change { it.accept(seen, suggesting.answers, user, Instant.now(), shopProducts.items()).also { changes -> TrialLog.saved(it, changes, seen) } } }
            sync()
        }
    }

    /** Kinds of shops that may belong in a new [category], see [kindsOfShopsFor]. None as long as the model is not here. */
    fun kindsOfShopsFor(category: String): Flow<List<String>> {
        if (modelFile.state != ModelState.Ready) return emptyFlow()
        return decisionModel.kindsOfShopsFor(category)
            .catch { if (it !is IOException) throw it } // Without them, the User still says it in their own words.
            .onCompletion { decisionModel.close() }
    }
}

private suspend fun CoroutineScope.stopAll() = coroutineContext.job.children.forEach { it.cancelAndJoin() }
