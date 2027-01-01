package io.github.filipbe.besave.settings.triallog

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.filipbe.besave.banks.BankAccess
import io.github.filipbe.besave.banks.BankProblem
import io.github.filipbe.besave.banks.BankRedirect
import io.github.filipbe.besave.banks.BankTransaction
import io.github.filipbe.besave.banks.reviewing.findReviews
import io.github.filipbe.besave.banks.isImported
import io.github.filipbe.besave.banks.suggesting.Answers
import io.github.filipbe.besave.banks.suggesting.ModelState
import io.github.filipbe.besave.banks.suggesting.Suggestion
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.orders.GmailProblem
import io.github.filipbe.besave.orders.GmailState
import io.github.filipbe.besave.orders.Sender
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

/** Where the log ends. The questions to the model end at half of it, because they are the most and tell the least. */
const val LARGEST_LOG = 8_000_000L

private val TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS")

enum class Trouble { NotConnected, NotImported, NamesNotFound, NamesRefused, NotChecked, NotEndedAtGoogle }

/** The errors that a login can end with, as OAuth calls them. */
enum class LoginError { AccessDenied, ServerError, TemporarilyUnavailable, InvalidRequest, InvalidScope, UnauthorizedClient, UnsupportedResponseType, Other }

/** Who the emails are from. Any is Allegro and all Payment Services at once, for a payment without a name. */
enum class Service { Payu, Przelewy24, Tpay, Autopay, Allegro, Any, Shops }

enum class SellerFound { Found, InDoubt, Unreadable, Missing }

/**
 * Records how well BeSave works while a User tries it out, see docs/settings/trial-log.md, which also says how to remove it.
 *
 * It is one for the whole app, so that the code which it watches need not pass it around. Everything happens on a thread
 * of its own, one after the other, and whatever goes wrong there stays there.
 */
object TrialLog {
    private val background = Executors.newSingleThreadExecutor { work -> Thread(work, "trial-log").apply { isDaemon = true } }
    private val dispatcher = background.asCoroutineDispatcher()

    /** What the log needs once the app has started. */
    private class Opened(context: Context) {
        val phone = Phone(context)
        val file = File(context.filesDir, "trial-log/besave-trial-log.txt")
        val numbers = Numbers(File(context.filesDir, "trial-log-numbers.json"))
        val decisions = Decisions(numbers)

        /** The last line of each event that says how something is, so that it is written only once it changes. */
        val states = mutableMapOf<Event, String>()
    }

    private var opened: Opened? = null
    private val works = AtomicInteger()

    var isOn by mutableStateOf(false)
        private set

    /** Goes on with a log that the User has begun. Call it once, when the app starts. */
    fun open(context: Context) {
        if (opened == null) watchCrashes()
        val now = Opened(context)
        opened = now
        isOn = now.file.exists()
        record { listOfNotNull(now.phone.started(), now.phone.lastExit()) }
    }

    /** Switching it off deletes the log. */
    fun switch(on: Boolean) {
        val opened = opened ?: return
        isOn = on
        if (on) {
            record { listOf(opened.phone.started()) }
        } else {
            quietly {
                opened.file.delete()
                opened.numbers.clear()
                opened.states.clear()
            }
        }
    }

    /** Deletes the log, and forgets the Ledger. */
    fun signOut() {
        switch(on = false)
        quietly { opened?.decisions?.forget() }
    }

    /** The log with all that has happened so far. */
    suspend fun file(): File? = withContext(dispatcher) { opened?.file?.takeIf { it.exists() } }

    // ---- How long things take

    /** Records how long [work] takes and how it ends. */
    inline fun <T> timed(work: Work, options: Int? = null, chars: Int? = null, block: () -> T): T {
        val started = begin(work, options, chars)
        try {
            return block().also { started.end() }
        } catch (e: Throwable) {
            started.end(e)
            throw e
        }
    }

    fun begin(work: Work, options: Int? = null, chars: Int? = null): Started {
        val number = if (work.long) works.incrementAndGet() else null
        if (work.long) record(work == Work.Question) { listOf(Line(Event.Began).with(Fact.Work, work).with(Fact.N, number).with(Fact.FreeMb, phone.freeMb)) }
        return Started(work, number, options, chars)
    }

    class Started internal constructor(private val work: Work, private val number: Int?, private val options: Int?, private val chars: Int?) {
        private val since = TimeSource.Monotonic.markNow()

        fun end(failure: Throwable? = null) {
            val time = since.elapsedNow().inWholeMilliseconds
            record(work == Work.Question) {
                listOf(
                    Line(Event.Ended).with(Fact.Work, work).with(Fact.N, number).with(Fact.Ms, time).with(Fact.Options, options).with(Fact.Chars, chars)
                        .with(Fact.Stopped, true.takeIf { failure is CancellationException })
                        .with(Fact.Failed, failure.takeIf { it !is CancellationException })
                )
            }
        }
    }

    // ---- Banks, Gmail and the model

    fun banks(access: BankAccess, problem: BankProblem?) = recordState {
        val now = Instant.now()
        val accounts = access.connections.flatMap { it.accounts }
        val line = Line(Event.Banks)
            .with(Fact.Connections, access.connections.size)
            .with(Fact.Over, access.connections.count { it.endsAt <= now })
            .with(Fact.Accounts, accounts.size)
            .with(Fact.Imported, accounts.count { it.isImported })
            .with(Fact.DaysLeft, access.connections.minOfOrNull { Duration.between(now, it.endsAt).toDays() })
        when (problem) {
            null -> line
            is BankProblem.NotConnected -> line.with(Fact.Problem, Trouble.NotConnected).with(Fact.Failed, problem.reason)
            is BankProblem.NotImported -> line.with(Fact.Problem, Trouble.NotImported).with(Fact.Failed, problem.failures.first().reason)
            is BankProblem.NamesNotFound -> line.with(Fact.Problem, Trouble.NamesNotFound).with(Fact.Failed, problem.reason)
            is BankProblem.NamesRefused -> line.with(Fact.Problem, Trouble.NamesRefused)
        }
    }

    /** What a bank's page said when it led back to BeSave. */
    fun bankLogin(redirect: BankRedirect) = record {
        val error = redirect.error?.let { code -> LoginError.entries.find { it.name.equals(code.replace("_", ""), ignoreCase = true) } ?: LoginError.Other }
        listOf(Line(Event.BankLogin).with(Fact.HasCode, redirect.code != null).with(Fact.Cancelled, redirect.isCancelled).with(Fact.Error, error))
    }

    fun gmail(state: GmailState, problem: GmailProblem?) = recordState {
        val line = Line(Event.Gmail).with(Fact.State, state)
        when (problem) {
            null -> line
            is GmailProblem.NotConnected -> line.with(Fact.Problem, Trouble.NotConnected).with(Fact.Failed, problem.reason)
            is GmailProblem.NotChecked -> line.with(Fact.Problem, Trouble.NotChecked).with(Fact.Failed, problem.reason)
            is GmailProblem.NotEndedAtGoogle -> line.with(Fact.Problem, Trouble.NotEndedAtGoogle).with(Fact.Failed, problem.reason)
        }
    }

    fun model(state: ModelState) = record {
        val isReady = state is ModelState.Ready
        val missing = state as? ModelState.Missing
        listOf(Line(Event.Model).with(Fact.Ready, isReady).with(Fact.LoadedMb, missing?.let { it.loaded shr 20 }).with(Fact.Failed, missing?.problem))
    }

    // ---- Emails

    /** What the emails about a payment said. Without a [sender], the bank named nobody, and only a User can tell. */
    fun emails(bankTransaction: BankTransaction, sender: Sender?, found: Int, read: Int? = null, unreadable: Int? = null, isSure: Boolean? = null) = record {
        val seller = when {
            isSure == true -> SellerFound.Found
            isSure == false || sender == null && found > 0 -> SellerFound.InDoubt
            unreadable != null && unreadable > 0 -> SellerFound.Unreadable
            else -> SellerFound.Missing
        }
        listOf(
            aboutPayment(Event.Emails, bankTransaction).with(Fact.Service, if (sender == null) Service.Any else Service.entries.find { it.name.equals(sender.service, ignoreCase = true) })
                .with(Fact.Found, found).with(Fact.Read, read).with(Fact.Unreadable, unreadable).with(Fact.Seller, seller)
        )
    }

    fun shopEmails(bankTransaction: BankTransaction, found: Int) = record {
        listOf(aboutPayment(Event.Emails, bankTransaction).with(Fact.Service, Service.Shops).with(Fact.Found, found))
    }

    /** How many products BeSave found in the emails of shops about a payment. */
    fun products(bankTransaction: BankTransaction, emails: Int, products: Int) = record {
        listOf(aboutPayment(Event.Products, bankTransaction).with(Fact.Emails, emails).with(Fact.Products, products))
    }

    private fun Opened.aboutPayment(event: Event, bankTransaction: BankTransaction) = Line(event).with(Fact.Payment, numbers.of(Thing.Payment, bankTransaction.id))

    // ---- Suggestions

    /** What the list shows now. It is remembered also while the log is off, because the User can switch it on before they decide. */
    fun shown(ledger: Ledger, answers: Answers, suggestions: Map<String, Suggestion>) =
        quietly { opened?.decisions?.show(Shown(ledger, answers, suggestions), isOn) }

    /** What waits after BeSave has made its Suggestions. */
    fun waiting(ledger: Ledger, suggestions: Collection<Suggestion>) = recordState {
        val reviews = ledger.findReviews()
        Line(Event.Waiting)
            .with(Fact.Payments, ledger.toReview.size)
            .with(Fact.Of, ledger.bankTransactions.size)
            .with(Fact.Reviews, reviews.joint.size + reviews.single.values.sumOf { it.size })
            .with(Fact.Suggested, suggestions.size)
            .with(Fact.Sure, suggestions.count { it.isSure })
    }

    /** What a User has saved: the [changes] to the Ledger [before] them. [accepted] are Suggestions from the list. */
    fun saved(before: Ledger, changes: Ledger, accepted: List<Suggestion>? = null) = record { decisions.linesAbout(before, changes, accepted) }

    // ---- Writing

    private fun recordState(line: Opened.() -> Line) = record {
        val now = line()
        val event = now.event
        if (states.put(event, now.toString()) == now.toString()) emptyList() else listOf(now)
    }

    private fun record(isAboutQuestion: Boolean = false, lines: Opened.() -> List<Line>) {
        val opened = opened
        if (!isOn || opened == null) return
        val at = LocalDateTime.now().format(TIME)
        quietly {
            val hasRoom = opened.file.length() < if (isAboutQuestion) LARGEST_LOG / 2 else LARGEST_LOG
            if (isOn && hasRoom) opened.linesOrLoss(lines).forEach { opened.write("$at $it\n", isNew = it.event == Event.Started) }
        }
    }

    /** What the log could not work out is at least known to be missing. */
    private fun Opened.linesOrLoss(lines: Opened.() -> List<Line>): List<Line> = try {
        lines()
    } catch (e: Exception) {
        listOf(Line(Event.Lost).with(Fact.Failed, e).with(Fact.Place, placeOf(e)))
    }

    /** The app may have ended in the middle of a line, so a new start leaves a gap. */
    private fun Opened.write(line: String, isNew: Boolean) {
        file.parentFile!!.mkdirs()
        file.appendText(if (isNew && file.length() > 0) "\n$line" else line)
    }

    private fun quietly(work: () -> Unit) = background.execute {
        try {
            work()
        } catch (_: Throwable) {
            // Whatever it is, the User has nothing to do with it.
        }
    }

    /** Android keeps why the app crashed, but with a message that could say anything. */
    private fun watchCrashes() {
        val android = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, failure ->
            crashed(failure)
            android?.uncaughtException(thread, failure)
        }
    }

    /** Waits until it is written, because the app ends now. */
    internal fun crashed(failure: Throwable) {
        record { listOf(Line(Event.Crashed).with(Fact.Failed, failure).with(Fact.Place, placeOf(failure))) }
        try {
            background.submit {}.get(1, TimeUnit.SECONDS)
        } catch (_: Exception) {
            // Then without it.
        }
    }

    private fun placeOf(failure: Throwable) = failure.stackTrace.run { find { "besave" in it.className } ?: firstOrNull() }
}
