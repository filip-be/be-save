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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.filipbe.besave.access.signin.SignOutDialog
import io.github.filipbe.besave.categories.CategoriesScreen
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.syncing.SyncBanner
import io.github.filipbe.besave.ledger.syncing.SyncState
import io.github.filipbe.besave.overview.Choices
import io.github.filipbe.besave.overview.OverviewScreen
import io.github.filipbe.besave.overview.RefundsCountSetting
import io.github.filipbe.besave.transactions.Expense
import io.github.filipbe.besave.transactions.Income
import io.github.filipbe.besave.transactions.Refund
import io.github.filipbe.besave.transactions.Transaction
import io.github.filipbe.besave.transactions.TransactionList
import io.github.filipbe.besave.transactions.TransactionScreen
import io.github.filipbe.besave.transactions.income.IncomeForm
import io.github.filipbe.besave.transactions.income.addIncome
import io.github.filipbe.besave.transactions.income.deleteIncome
import io.github.filipbe.besave.transactions.income.editIncome
import io.github.filipbe.besave.transactions.income.toDraft
import io.github.filipbe.besave.transactions.manualentry.ExpenseForm
import io.github.filipbe.besave.transactions.manualentry.addExpense
import io.github.filipbe.besave.transactions.manualentry.deleteExpense
import io.github.filipbe.besave.transactions.manualentry.editExpense
import io.github.filipbe.besave.transactions.manualentry.toDraft
import io.github.filipbe.besave.transactions.refunds.RefundForm
import io.github.filipbe.besave.transactions.refunds.addRefund
import io.github.filipbe.besave.transactions.refunds.deleteRefund
import io.github.filipbe.besave.transactions.refunds.editRefund
import io.github.filipbe.besave.transactions.refunds.toDraft
import java.io.Serializable
import java.time.LocalDate

/**
 * Where the User can be. Serializable, so that Android can restore it.
 * An edit names the version it started from, because a sync may bring a newer one in the meantime.
 */
private sealed interface Screen : Serializable {
    data object Overview : Screen
    data object Transactions : Screen
    data object Categories : Screen
    data class OneTransaction(val id: String) : Screen
    data object AddExpense : Screen
    data class EditExpense(val version: String) : Screen
    data class AddRefund(val expenseId: String) : Screen
    data class EditRefund(val version: String) : Screen
    data object AddIncome : Screen
    data class EditIncome(val version: String) : Screen
}

/** Lets the end of a list scroll out from under the Add Expense button. */
val ADD_BUTTON_SPACE = 88.dp

private val tabs = listOf(Screen.Overview, Screen.Transactions, Screen.Categories)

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
    BackHandler(enabled = screens.size > 1) { close() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titleOf(screen, ledger)) },
                navigationIcon = {
                    if (screen !in tabs) {
                        IconButton(::close) { Icon(painterResource(R.drawable.back), stringResource(R.string.back)) }
                    }
                },
                actions = { if (screen in tabs) AccountMenu(user, model.waiting, model::signOut) },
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
            states.SaveableStateProvider(screen) {
                when (screen) {
                    Screen.Overview -> Refreshable(model) {
                        OverviewScreen(ledger, today, refundsCount.value, refundsCount::change) { open(Screen.OneTransaction(it.id)) }
                    }

                    Screen.Transactions -> Refreshable(model) {
                        TransactionList(ledger) { open(Screen.OneTransaction(it.id)) }
                    }

                    Screen.Categories -> Refreshable(model) { CategoriesScreen(ledger, model::save) }

                    is Screen.OneTransaction -> IfPresent(ledger.transaction(screen.id), ::close) { transaction ->
                        TransactionScreen(
                            ledger = ledger,
                            transaction = transaction,
                            onEdit = {
                                open(
                                    when (transaction) {
                                        is Expense -> Screen.EditExpense(transaction.version)
                                        is Refund -> Screen.EditRefund(transaction.version)
                                        is Income -> Screen.EditIncome(transaction.version)
                                    }
                                )
                            },
                            onDelete = {
                                model.save { user, now ->
                                    when (transaction) {
                                        is Expense -> deleteExpense(transaction, user, now)
                                        is Refund -> deleteRefund(transaction, user, now)
                                        is Income -> deleteIncome(transaction, user, now)
                                    }
                                }
                            },
                            onAddRefund = { open(Screen.AddRefund(transaction.id)) },
                            onOpen = { open(Screen.OneTransaction(it.id)) },
                        )
                    }

                    Screen.AddExpense -> Column {
                        ExpenseOrIncome(screen, ::switchTo)
                        ExpenseForm(ledger, edited = null, today) { draft ->
                            finish(screen) {
                                model.save { user, now -> addExpense(draft, user, now) }
                            }
                        }
                    }

                    Screen.AddIncome -> Column {
                        ExpenseOrIncome(screen, ::switchTo)
                        IncomeForm(ledger, edited = null, today) { draft ->
                            finish(screen) {
                                model.save { user, now -> addIncome(draft, user, now) }
                            }
                        }
                    }

                    is Screen.EditIncome -> {
                        val income = ledger.incomeVersions.first { it.version == screen.version }
                        IncomeForm(ledger, income, today) { draft ->
                            finish(screen) {
                                if (draft != income.toDraft()) model.save { user, now -> editIncome(income, draft, user, now) }
                            }
                        }
                    }

                    is Screen.EditExpense -> {
                        val expense = ledger.expenseVersions.first { it.version == screen.version }
                        ExpenseForm(ledger, expense, today) { draft ->
                            finish(screen) {
                                if (draft != expense.toDraft()) model.save { user, now -> editExpense(expense, draft, user, now) }
                            }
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
                                    if (draft != refund.toDraft()) model.save { user, now -> editRefund(refund, draft, user, now) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun titleOf(screen: Screen, ledger: Ledger) = stringResource(
    when (screen) {
        Screen.Overview -> R.string.overview
        Screen.Transactions -> R.string.transactions
        Screen.Categories -> R.string.categories
        is Screen.OneTransaction -> when (screen.id) {
            in ledger.refunds -> R.string.refund
            in ledger.incomes -> R.string.income
            else -> R.string.expense
        }
        Screen.AddExpense -> R.string.add_expense
        is Screen.EditExpense -> R.string.edit_expense
        is Screen.AddRefund -> R.string.add_refund
        is Screen.EditRefund -> R.string.edit_refund
        Screen.AddIncome -> R.string.add_income
        is Screen.EditIncome -> R.string.edit_income
    }
)

private fun Ledger.transaction(id: String): Transaction? = expenses[id] ?: refunds[id] ?: incomes[id]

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

/** Leaves the screen when what it shows is deleted, here or by another User. */
@Composable
private fun <T : Any> IfPresent(item: T?, onGone: () -> Unit, content: @Composable (T) -> Unit) {
    if (item == null) LaunchedEffect(Unit) { onGone() } else content(item)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Refreshable(model: BeSaveViewModel, content: @Composable () -> Unit) {
    // Only a sync the User asked for shows the spinner, because others happen after every change.
    var asked by remember { mutableStateOf(false) }
    val syncing = model.syncState == SyncState.Syncing
    LaunchedEffect(syncing) { if (!syncing) asked = false }

    PullToRefreshBox(
        isRefreshing = asked && syncing,
        onRefresh = {
            asked = true
            model.sync()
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
private fun AccountMenu(user: String, waiting: Int, onSignOut: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    var signingOut by rememberSaveable { mutableStateOf(false) }

    Box {
        IconButton({ open = true }) { Icon(painterResource(R.drawable.more), stringResource(R.string.more)) }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.signed_in_as, user)) }, onClick = {}, enabled = false)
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
