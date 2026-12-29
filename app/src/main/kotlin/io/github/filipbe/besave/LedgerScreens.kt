package io.github.filipbe.besave

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.filipbe.besave.access.signin.SignOutDialog
import io.github.filipbe.besave.banks.BankConnection
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.bankaccounts.BankAccountsScreen
import io.github.filipbe.besave.banks.bankaccounts.BankBanner
import io.github.filipbe.besave.banks.bankaccounts.ChooseAccountsScreen
import io.github.filipbe.besave.banks.bankaccounts.PickBankScreen
import io.github.filipbe.besave.banks.bankaccounts.RegistrationScreen
import io.github.filipbe.besave.banks.bankaccounts.renameBankAccount
import io.github.filipbe.besave.banks.missingnames.MonthToReview
import io.github.filipbe.besave.banks.reviewing.Decision
import io.github.filipbe.besave.banks.reviewing.JointReviewScreen
import io.github.filipbe.besave.banks.reviewing.Question
import io.github.filipbe.besave.banks.reviewing.QuestionDialog
import io.github.filipbe.besave.banks.reviewing.ReviewScreen
import io.github.filipbe.besave.banks.reviewing.decide
import io.github.filipbe.besave.banks.reviewing.decisionIn
import io.github.filipbe.besave.banks.reviewing.deleteOwnTransfer
import io.github.filipbe.besave.banks.reviewing.dismiss
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.banks.reviewing.likelyDecisionAbout
import io.github.filipbe.besave.banks.reviewing.questionsAbout
import io.github.filipbe.besave.banks.reviewing.similarTo
import io.github.filipbe.besave.banks.suggesting.ModelDownload
import io.github.filipbe.besave.banks.suggesting.Suggestion
import io.github.filipbe.besave.categories.CategoriesScreen
import io.github.filipbe.besave.ledger.Dated
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.ledgerWith
import io.github.filipbe.besave.ledger.syncing.SyncBanner
import io.github.filipbe.besave.ledger.syncing.SyncState
import io.github.filipbe.besave.ledger.syncing.connections
import io.github.filipbe.besave.merchants.MerchantScreen
import io.github.filipbe.besave.merchants.MerchantsScreen
import io.github.filipbe.besave.merchants.askAbout
import io.github.filipbe.besave.orders.EmailsAbout
import io.github.filipbe.besave.orders.FoundEmail
import io.github.filipbe.besave.orders.GmailBanner
import io.github.filipbe.besave.orders.GmailSettings
import io.github.filipbe.besave.orders.GmailState
import io.github.filipbe.besave.orders.orderFrom
import io.github.filipbe.besave.orders.orderWith
import io.github.filipbe.besave.orders.saysWhatWasBought
import io.github.filipbe.besave.orders.sellersSharing
import io.github.filipbe.besave.orders.usedSources
import io.github.filipbe.besave.overview.Choices
import io.github.filipbe.besave.overview.OverviewScreen
import io.github.filipbe.besave.overview.RefundsCountSetting
import io.github.filipbe.besave.settings.SettingsScreen
import io.github.filipbe.besave.settings.triallog.TrialLogSettings
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.OwnTransfer
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.TransactionList
import io.github.filipbe.besave.transactions.TransactionScreen
import io.github.filipbe.besave.transactions.income.IncomeForm
import io.github.filipbe.besave.transactions.income.deleteIncome
import io.github.filipbe.besave.transactions.income.newIncome
import io.github.filipbe.besave.transactions.income.toDraft
import io.github.filipbe.besave.transactions.manualentry.ExpenseForm
import io.github.filipbe.besave.transactions.manualentry.deleteExpense
import io.github.filipbe.besave.transactions.manualentry.newExpense
import io.github.filipbe.besave.transactions.manualentry.toDraft
import io.github.filipbe.besave.transactions.refunds.RefundForm
import io.github.filipbe.besave.transactions.refunds.addRefund
import io.github.filipbe.besave.transactions.refunds.deleteRefund
import io.github.filipbe.besave.transactions.refunds.editRefund
import io.github.filipbe.besave.transactions.refunds.toDraft
import java.io.Serializable
import java.time.Instant
import java.time.LocalDate

/**
 * Where the User can be. Serializable, so that Android can restore it.
 * An edit names the version it started from, because a sync may bring a newer one in the meantime.
 */
private sealed interface Screen : Serializable {
    data object Overview : Screen
    data object Transactions : Screen
    data object Categories : Screen
    data object Merchants : Screen
    data class OneMerchant(val id: String) : Screen
    data class OneTransaction(val id: String) : Screen
    data object AddExpense : Screen
    data class EditExpense(val version: String) : Screen
    data class AddRefund(val expenseId: String) : Screen
    data class EditRefund(val version: String) : Screen
    data object AddIncome : Screen
    data class EditIncome(val version: String) : Screen

    data class ReviewTogether(val id: String) : Screen

    /** The version is a waiting Bank Transaction, maybe from a [ReviewTogether], or an earlier decision about one. */
    data class Review(val version: String, val decision: Decision, val separately: Boolean = false) : Screen
    data object BankAccounts : Screen
    data object Registration : Screen
    /** For a new Bank Connection, or to go on with the session that it [renews]. */
    data class PickBank(val renews: String? = null) : Screen
    data class ChooseAccounts(val sessionId: String) : Screen
    data object Settings : Screen
}

/** A decision, also about those [alike], that waits for the answers to the [questions]. */
private data class Asked(
    val form: Screen,
    val before: Dated?,
    val decision: Transaction,
    val alike: List<BankTransaction>,
    val onlyThis: Boolean,
    /** See [decide]. */
    val names: List<String>,
    val questions: List<Question>,
    /** What the User has already answered about Parts, see [decide]. */
    val partsFromNowOn: Map<String, Set<String>> = emptyMap(),
)

/** Lets the end of a list scroll out from under the Add Expense button. */
val ADD_BUTTON_SPACE = 88.dp

private val tabs = listOf(Screen.Overview, Screen.Transactions, Screen.Categories, Screen.Merchants)

/** Everything a User can do once the Ledger is on the phone and unlocked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreens(
    model: BeSaveViewModel,
    user: String,
    refundsCount: RefundsCountSetting,
    onSignIn: () -> Unit,
    today: () -> LocalDate,
) {
    val ledger = model.ledger
    val suggestions by produceState(emptyMap<String, Suggestion>(), ledger, model.suggesting.answers, model.shopProducts.found) { value = model.findSuggestions() }
    var screens by rememberSaveable { mutableStateOf(listOf<Screen>(Screen.Overview)) }
    val screen = screens.last()
    val states = rememberSaveableStateHolder()

    fun open(next: Screen) {
        screens = screens + next
    }

    fun close() {
        if (screens.size == 1) return
        states.removeState(screens.last())
        screens = screens.dropLast(1)
    }

    /** Replaces a form, and forgets what was filled in there. */
    fun switchTo(form: Screen) {
        if (screens.last() == form) return
        states.removeState(screens.last())
        screens = screens.dropLast(1) + form
    }

    /** Saves a form and closes it, once, however fast the User taps. */
    fun finish(form: Screen, save: () -> Unit) {
        if (screens.last() != form) return
        close()
        save()
    }

    var asked by remember { mutableStateOf<Asked?>(null) }

    /**
     * Saves what a User filled in on a [form], in place of [before] if there was something, and the same for those
     * [alike]. If BeSave would have decided otherwise, it asks first, and the form stays open until there is an answer.
     * A User who opened one of those that wait together has already said that it is for [onlyThis] one. In the Review
     * of those, they wait under the [names].
     */
    fun saveForm(
        form: Screen,
        before: Dated?,
        alike: List<BankTransaction> = emptyList(),
        onlyThis: Boolean = false,
        names: List<String> = emptyList(),
        decision: (user: String, now: Instant) -> Transaction,
    ) {
        if (screens.last() != form || asked != null) return
        val decided = decision(user, Instant.now())
        val questions = model.ledger.questionsAbout(before, decided, Instant.now(), onlyThis, names.firstOrNull())
        if (questions.isEmpty()) {
            finish(form) { model.save { _, now -> decide(before, decided, now, onlyThis, alike = alike, names = names) } }
        } else {
            asked = Asked(form, before, decided, alike, onlyThis, names, questions)
        }
    }

    /** Makes what an email says the Order of a payment, and goes on with what is left to review. */
    fun useEmail(form: Screen.Review, bankTransaction: BankTransaction, email: FoundEmail.OfPayment) {
        if (screens.last() != form) return
        model.save { user, now -> ledgerWith(listOf(orderFrom(email.order, setOf(email.source), bankTransaction, user, now))) }
        val joint = model.ledger.findReviews().joint.find { bankTransaction in it.bankTransactions }
        when {
            bankTransaction.id !in model.ledger.toReview -> close()
            joint != null -> switchTo(Screen.ReviewTogether(joint.id))
            else -> switchTo(form.copy(decision = model.ledger.likelyDecisionAbout(bankTransaction)))
        }
    }
    BackHandler(enabled = screens.size > 1) { close() }

    val browser = LocalUriHandler.current
    val access = model.banks.access
    fun renew(connection: BankConnection) = model.logInToBank(connection.bank, connection.sessionId, openPage = browser::openUri)

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val context = LocalContext.current
    LaunchedEffect(model) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.import()
            connections(context).collect { model.import() }
        }
    }
    LaunchedEffect(model.bankRedirect) {
        val redirect = model.bankRedirect ?: return@LaunchedEffect
        model.bankRedirect = null
        val login = model.banks.loginOf(redirect) ?: return@LaunchedEffect
        screens = listOf(Screen.Overview, Screen.BankAccounts)
        model.finishBankLogin(login, redirect) { open(Screen.ChooseAccounts(it.sessionId)) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titleOf(screen, ledger)) },
                navigationIcon = {
                    if (screen !in tabs) {
                        IconButton(::close) { Icon(painterResource(R.drawable.back), stringResource(R.string.back)) }
                    }
                },
                actions = {
                    if (screen in tabs) {
                        AccountMenu(user, model.waiting, { open(Screen.BankAccounts) }, { open(Screen.Settings) }, model::signOut)
                    }
                },
            )
        },
        bottomBar = {
            if (screen in tabs) TabBar(screen) { screens = listOf(it) }
        },
        floatingActionButton = {
            if (screen == Screen.Overview || screen == Screen.Transactions) {
                ExtendedFloatingActionButton({ open(Screen.AddExpense) }) {
                    Icon(painterResource(R.drawable.add), contentDescription = null)
                    Text(stringResource(R.string.add_expense), Modifier.padding(start = 12.dp))
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).consumeWindowInsets(padding)) {
            SyncBanner(model.syncState, model.waiting, onSignIn)
            if (screen in tabs || screen == Screen.BankAccounts) {
                BankBanner(
                    ledger = ledger,
                    access = access,
                    problem = model.bankProblem,
                    onRenew = ::renew,
                    onPause = { accountId -> model.pauseImports(accountId, paused = true) },
                    onPickBank = { renews -> open(Screen.PickBank(renews)) },
                )
            }
            if (screen in tabs) {
                GmailBanner(model.gmail.state, model.searchProblem, model.orderSearch.unreadable, model.askingGoogle, model::connectGmail, model::finishConnectingGmail)
            }
            states.SaveableStateProvider(screen) {
                when (screen) {
                    Screen.Overview -> Refreshable(model) {
                        OverviewScreen(ledger, today, refundsCount.value, refundsCount::change) { open(Screen.OneTransaction(it.id)) }
                    }

                    Screen.Transactions -> Refreshable(model) {
                        TransactionList(
                            ledger = ledger,
                            suggestions = suggestions,
                            onAccept = model::accept,
                            onReview = { open(Screen.ReviewTogether(it.id)) },
                            onReviewOne = { open(Screen.Review(it.version, suggestions[it.id]?.decision ?: ledger.likelyDecisionAbout(it))) },
                            onOpen = { open(Screen.OneTransaction(it.id)) },
                        ) { month ->
                            MonthToReview(ledger, access, month, model.reachingBanks, model::getNames) { connection, wanted ->
                                model.logInToBank(connection.bank, connection.sessionId, wanted, browser::openUri)
                            }
                        }
                    }

                    Screen.Categories -> Refreshable(model) { CategoriesScreen(ledger, model::save) }

                    Screen.Merchants -> Refreshable(model) { MerchantsScreen(ledger) { open(Screen.OneMerchant(it.id)) } }

                    is Screen.OneMerchant -> IfPresent(ledger.merchants[screen.id].takeIf { screen.id !in ledger.joins }, ::close) { merchant ->
                        MerchantScreen(ledger, merchant, model::save, model::save) { change -> finish(screen) { model.save(change) } }
                    }

                    is Screen.OneTransaction -> IfPresent(ledger.transaction(screen.id), ::close) { transaction ->
                        TransactionScreen(
                            ledger = ledger,
                            transaction = transaction,
                            onEdit = {
                                val isImported = transaction.id in ledger.bankTransactions
                                open(
                                    when {
                                        isImported -> Screen.Review(transaction.version, decisionIn(transaction))
                                        transaction is Refund -> Screen.EditRefund(transaction.version)
                                        transaction is Income -> Screen.EditIncome(transaction.version)
                                        else -> Screen.EditExpense(transaction.version)
                                    }
                                )
                            },
                            onDelete = {
                                model.save { user, now ->
                                    when (transaction) {
                                        is Expense -> deleteExpense(transaction, user, now)
                                        is Refund -> deleteRefund(transaction, user, now)
                                        is Income -> deleteIncome(transaction, user, now)
                                        is OwnTransfer -> deleteOwnTransfer(transaction, user, now)
                                    }
                                }
                            },
                            onAddRefund = { open(Screen.AddRefund(transaction.id)) },
                            onOpen = { open(Screen.OneTransaction(it.id)) },
                        )
                    }

                    Screen.AddExpense -> Column {
                        ExpenseOrIncome(screen, ::switchTo)
                        ExpenseForm(ledger, edited = null, today, onSaveCategory = model::save) { draft ->
                            saveForm(screen, before = null) { user, now -> newExpense(draft, user, now) }
                        }
                    }

                    Screen.AddIncome -> Column {
                        ExpenseOrIncome(screen, ::switchTo)
                        IncomeForm(ledger, edited = null, today, onSaveCategory = model::save) { draft ->
                            saveForm(screen, before = null) { user, now -> newIncome(draft, user, now) }
                        }
                    }

                    is Screen.ReviewTogether -> {
                        val reviews = remember(ledger) { ledger.findReviews() }
                        // Another User can decide it while this one still answers a question about it.
                        val onGone = {
                            asked = null
                            close()
                        }
                        IfPresent(reviews.joint.find { it.id == screen.id }, onGone) { review ->
                            JointReviewScreen(
                                ledger = ledger,
                                review = review,
                                similar = remember(reviews, review) { reviews.similarTo(review) },
                                suggestion = suggestions[review.id],
                                shopItems = remember(ledger, model.shopProducts.found) { model.shopProducts.items() },
                                onSaveCategory = model::save,
                                onOpen = { open(Screen.Review(it.version, ledger.likelyDecisionAbout(it), separately = true)) },
                                onAskAlways = { names, name, known -> finish(screen) { model.save { user, now -> askAbout(names, known, user, now, name) } } },
                                onDecide = { bankTransactions, names, decide -> saveForm(screen, bankTransactions.first(), bankTransactions.drop(1), names = names, decision = decide) },
                            )
                        }
                    }

                    is Screen.Review -> {
                        val before = ledger.datedVersions.first { it.version == screen.version }
                        ReviewScreen(
                            ledger = ledger,
                            before = before,
                            decision = screen.decision,
                            separately = screen.separately,
                            suggestion = suggestions[before.id].takeIf { before is BankTransaction },
                            today = today,
                            onSwitch = { switchTo(screen.copy(decision = it)) },
                            onSaveCategory = model::save,
                            onDecide = { saveForm(screen, before, onlyThis = screen.separately, decision = it) },
                            onDismiss = { finish(screen) { model.save { user, now -> dismiss(it, user, now) } } },
                            onClose = { finish(screen) {} },
                            emails = {
                                if (before is BankTransaction && model.gmail.state != GmailState.NotConnected) {
                                    EmailsAbout(
                                        bankTransaction = before,
                                        used = ledger.usedSources,
                                        read = model::emailsAbout,
                                        // An Order that names the products already is worth more.
                                        productsIn = { email -> if (ledger.orders[before.id]?.saysWhatWasBought == true) emptyList() else model.shopProducts.productsIn(email, before) },
                                        onPick = { useEmail(screen, before, it) },
                                        onKeep = { email, items -> model.save { user, now -> ledgerWith(listOf(orderWith(items, email.source, before, user, now))) } },
                                    )
                                }
                            },
                        )
                    }

                    Screen.BankAccounts -> BankAccountsScreen(
                        ledger = ledger,
                        access = access,
                        busy = model.reachingBanks,
                        today = today,
                        onRename = { bankAccount, name -> model.save { user, now -> renameBankAccount(bankAccount, name, user, now) } },
                        onStartOn = model::startOn,
                        onPause = model::pauseImports,
                        onChooseAccounts = { open(Screen.ChooseAccounts(it.sessionId)) },
                        onRenew = ::renew,
                        onAddBank = { open(if (access.applicationId == null) Screen.Registration else Screen.PickBank()) },
                        onRegistration = { open(Screen.Registration) },
                    )

                    Screen.Registration -> RegistrationScreen(access.applicationId, model.banks.certificate) { applicationId ->
                        finish(screen) {
                            model.banks.register(applicationId)
                            open(Screen.PickBank())
                        }
                    }

                    is Screen.PickBank -> PickBankScreen(model::findBanks) { bank ->
                        finish(screen) { model.logInToBank(bank.name, screen.renews, openPage = browser::openUri) }
                    }

                    is Screen.ChooseAccounts -> IfPresent(access.connections.find { it.sessionId == screen.sessionId }, ::close) { connection ->
                        ChooseAccountsScreen(ledger, connection, today) { choices, startsOn ->
                            finish(screen) { model.importFrom(connection, choices, startsOn) }
                        }
                    }

                    Screen.Settings -> SettingsScreen {
                        GmailSettings(
                            state = model.gmail.state,
                            problem = model.gmailProblem,
                            busy = model.askingGoogle,
                            onOpen = model::checkGmail,
                            onConnect = model::connectGmail,
                            onBack = model::finishConnectingGmail,
                            onDisconnect = model::disconnectGmail,
                        )
                        ModelDownload(model.modelFile, model::downloadModel)
                        TrialLogSettings()
                    }

                    is Screen.EditIncome -> {
                        val income = ledger.incomeVersions.first { it.version == screen.version }
                        IncomeForm(ledger, income, today, onSaveCategory = model::save) { draft ->
                            if (draft == income.toDraft()) finish(screen) {} else saveForm(screen, income) { user, now -> newIncome(draft, user, now) }
                        }
                    }

                    is Screen.EditExpense -> {
                        val expense = ledger.expenseVersions.first { it.version == screen.version }
                        ExpenseForm(ledger, expense, today, onSaveCategory = model::save) { draft ->
                            if (draft == ledger.toDraft(expense)) finish(screen) {} else saveForm(screen, expense) { user, now -> newExpense(draft, user, now) }
                        }
                    }

                    is Screen.AddRefund -> IfPresent(ledger.expenses[screen.expenseId], ::close) { expense ->
                        RefundForm(ledger, expense, edited = null, today) { draft ->
                            finish(screen) {
                                model.save { user, now -> addRefund(draft, expense, user, now) }
                            }
                        }
                    }

                    is Screen.EditRefund -> {
                        val refund = ledger.refundVersions.first { it.version == screen.version }
                        IfPresent(ledger.expenses[refund.expenseId], ::close) { expense ->
                            RefundForm(ledger, expense, refund, today) { draft ->
                                finish(screen) {
                                    if (draft != ledger.toDraft(refund)) model.save { user, now -> editRefund(refund, draft, user, now) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    asked?.let { current ->
        val question = current.questions.first()

        /** Goes on with the next question, or saves. [othersFrom] is null for only this one. */
        fun answer(othersFrom: Set<String>?) {
            if (asked != current) return // A second fast tap.
            val partId = question.partId
            val partsFromNowOn = if (partId == null || othersFrom == null) current.partsFromNowOn else current.partsFromNowOn + (partId to othersFrom)
            asked = current.copy(questions = current.questions.drop(1), partsFromNowOn = partsFromNowOn).takeIf { it.questions.isNotEmpty() }
            if (asked != null) return
            finish(current.form) {
                model.save { _, now ->
                    decide(current.before, current.decision, now, othersFrom == null, othersFrom.orEmpty(), current.alike, partsFromNowOn, current.names)
                }
            }
        }
        key(question) {
            QuestionDialog(
                question = question,
                count = current.alike.size + 1,
                // It would be about a part of a payment that may have to wait for the others who share it.
                onOnlyThis = if (current.names.isNotEmpty() && ledger.areShared(current.alike + listOfNotNull(current.before as? BankTransaction))) null else ({ answer(null) }),
                onFromNowOn = ::answer,
                onCancel = { asked = null },
            )
        }
    }
}

@Composable
private fun titleOf(screen: Screen, ledger: Ledger) = stringResource(
    when (screen) {
        Screen.Overview -> R.string.overview
        Screen.Transactions -> R.string.transactions
        Screen.Categories -> R.string.categories
        Screen.Merchants -> R.string.merchants
        is Screen.OneMerchant -> R.string.merchant
        is Screen.OneTransaction -> when (screen.id) {
            in ledger.refunds -> R.string.refund
            in ledger.incomes -> R.string.income
            in ledger.ownTransfers -> R.string.own_transfer
            else -> R.string.expense
        }
        Screen.AddExpense -> R.string.add_expense
        is Screen.EditExpense -> R.string.edit_expense
        is Screen.AddRefund -> R.string.add_refund
        is Screen.EditRefund -> R.string.edit_refund
        Screen.AddIncome -> R.string.add_income
        is Screen.EditIncome -> R.string.edit_income
        is Screen.ReviewTogether, is Screen.Review -> R.string.review
        Screen.BankAccounts -> R.string.bank_accounts
        Screen.Registration -> R.string.registration
        is Screen.PickBank -> R.string.connect_bank
        is Screen.ChooseAccounts -> R.string.choose_accounts
        Screen.Settings -> R.string.settings
    }
)

private fun Ledger.transaction(id: String): Transaction? = expenses[id] ?: refunds[id] ?: incomes[id] ?: ownTransfers[id]

/** One button adds both, because Expenses are far more common and should stay one tap away. */
@Composable
private fun ExpenseOrIncome(current: Screen, onSwitch: (Screen) -> Unit) = Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
    Choices(
        options = listOf(
            Screen.AddExpense to stringResource(R.string.expense),
            Screen.AddIncome to stringResource(R.string.income),
        ),
        isChosen = { it == current },
        onChoose = onSwitch,
    )
}

private fun Ledger.areShared(bankTransactions: List<BankTransaction>) = bankTransactions.any { sellersSharing(it).isNotEmpty() }

/** Leaves the screen when what it shows is deleted, here or by another User. */
@Composable
private fun <T : Any> IfPresent(item: T?, onGone: () -> Unit, content: @Composable (T) -> Unit) {
    if (item == null) LaunchedEffect(Unit) { onGone() } else content(item)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Refreshable(model: BeSaveViewModel, content: @Composable () -> Unit) {
    // Only what the User asked for shows the spinner, because syncs happen after every change.
    var asked by remember { mutableStateOf(false) }
    val busy = model.syncState == SyncState.Syncing || model.reachingBanks
    LaunchedEffect(busy) { if (!busy) asked = false }

    PullToRefreshBox(
        isRefreshing = asked && busy,
        onRefresh = {
            asked = true
            model.refresh()
        },
        modifier = Modifier.fillMaxSize(),
    ) { content() }
}

@Composable
private fun TabBar(current: Screen, onOpen: (Screen) -> Unit) = NavigationBar {
    listOf(
        Triple(Screen.Overview, R.drawable.overview, R.string.overview),
        Triple(Screen.Transactions, R.drawable.transactions, R.string.transactions),
        Triple(Screen.Categories, R.drawable.categories, R.string.categories),
        Triple(Screen.Merchants, R.drawable.merchants, R.string.merchants),
    ).forEach { (screen, icon, label) ->
        NavigationBarItem(
            selected = screen == current,
            onClick = { onOpen(screen) },
            icon = { Icon(painterResource(icon), contentDescription = null) },
            label = { Text(stringResource(label)) },
        )
    }
}

@Composable
private fun AccountMenu(user: String, waiting: Int, onBankAccounts: () -> Unit, onSettings: () -> Unit, onSignOut: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var signingOut by rememberSaveable { mutableStateOf(false) }

    Box {
        IconButton({ open = true }) { Icon(painterResource(R.drawable.more), stringResource(R.string.more)) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.signed_in_as, user)) }, onClick = {}, enabled = false)
            DropdownMenuItem({ Text(stringResource(R.string.bank_accounts)) }, onClick = {
                open = false
                onBankAccounts()
            })
            DropdownMenuItem({ Text(stringResource(R.string.settings)) }, onClick = {
                open = false
                onSettings()
            })
            DropdownMenuItem({ Text(stringResource(R.string.sign_out)) }, onClick = {
                open = false
                signingOut = true
            })
        }
    }
    if (signingOut) {
        SignOutDialog(
            waiting = waiting,
            onSignOut = {
                signingOut = false
                onSignOut()
            },
            onCancel = { signingOut = false },
        )
    }
}
