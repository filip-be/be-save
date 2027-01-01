package io.github.filipbe.besave.settings.triallog

import com.google.android.gms.common.api.ApiException
import com.microsoft.identity.client.exception.MsalException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What a line is about. The doc says what each means. */
enum class Event {
    Started, LastExit, Crashed,
    Began, Ended,
    Banks, BankLogin, Gmail, Model,
    Emails, Products, PickedEmail,
    Waiting, Accepted, Decided, Corrected, MerchantChanged,
    Lost,
}

/** What a line can say about it. */
enum class Fact {
    Version, Build, Phone, Android, MemoryMb, FreeMb, Reason, Status, Importance, UsedMb, At, By, Place,
    Work, N, Ms, Stopped, Options, Chars, Failed,
    Connections, Over, Accounts, Imported, DaysLeft, Problem, HasCode, Cancelled, Error, State, Ready, LoadedMb,
    Payment, Merchant, Service, Found, Read, Unreadable, Seller, Emails, Products,
    Payments, Of, Reviews, Listed, Accepted,
    Way, Decided, Suggested, Sure, Rule, Basis, Kind, First, Second, Third, ByName, IsService, Gone, Saved, Answer, Via, From, To,
}

/** What BeSave spends time on. It also writes down when a [long] one begins, because Android may end the app before the work is over. */
enum class Work(val long: Boolean = true) {
    Sync, Import, ReadAccount(long = false),
    FindOrders, SearchGmail(long = false), ReadEmail(long = false),
    DownloadModel, LoadModel, Question, Suggest,
}

/**
 * One line of the log: an event and `fact=value` pairs. Nothing personal can get into it, because no function here takes a
 * text: a value is a number, a day, a name from BeSave's own code, or a [CategoryCode]. Null is left out.
 */
class Line(val event: Event) {
    private val facts = StringBuilder()

    fun with(fact: Fact, value: Int?) = put(fact, value)
    fun with(fact: Fact, value: Long?) = put(fact, value)
    fun with(fact: Fact, value: Boolean?) = put(fact, value?.let { if (it) "yes" else "no" })
    fun with(fact: Fact, value: Enum<*>?) = put(fact, value?.let(::codeOf))
    fun with(fact: Fact, value: LocalDateTime?) = put(fact, value?.format(SECONDS))
    fun with(fact: Fact, probability: Double?) = put(fact, probability?.let(::format))
    fun with(fact: Fact, category: CategoryCode?, probability: Double?) = put(fact, category?.let { "${it.code}:${format(probability!!)}" })
    fun with(fact: Fact, kind: Kind, category: CategoryCode?) = put(fact, listOfNotNull(codeOf(kind), category?.code).joinToString(":"))
    fun with(fact: Fact, failure: Throwable?) = put(fact, failure?.let(::codeOf))

    /** Where in the code it happened. */
    fun with(fact: Fact, place: StackTraceElement?) = put(fact, place?.let { "${it.fileName}:${it.lineNumber}" })

    /** What Android and Gradle say about the phone and the app. */
    internal fun withBuild(fact: Fact, constant: BuildConstant) = put(fact, constant.value.replace(NOT_A_WORD, "-"))

    private fun put(fact: Fact, value: Any?) = apply { if (value != null) facts.append(" ${codeOf(fact)}=$value") }

    override fun toString() = codeOf(event) + facts
}

private val SECONDS = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss")
private val NOT_A_WORD = Regex("""[^A-Za-z0-9._-]+""")
private val CAPITAL = Regex("""(?<=[a-z0-9])(?=[A-Z])""")

/** OwnTransfer becomes own-transfer. */
private fun codeOf(name: Enum<*>) = name.name.replace(CAPITAL, "-").lowercase()

private fun format(probability: Double) = "%.3f".format(Locale.ROOT, probability)

/** What went wrong, and what caused that. The message can hold a name or an address, so only its code gets here. */
private fun codeOf(failure: Throwable): String = generateSequence(failure) { it.cause }.take(4).map { one ->
    val code = when (one) {
        is ApiException -> "${one.statusCode}"
        is MsalException -> one.errorCode.takeIf(WORD::matches)
        else -> refusalIn(one.message.orEmpty().trim())
    }
    listOfNotNull(one.javaClass.name.substringAfterLast('.').substringAfterLast('$'), code).joinToString(":")
}.distinct().joinToString("<") // Coroutines wrap an exception in a copy of itself.

/** Codes are one word, such as accessNotConfigured or ASPSP_ERROR. */
private val WORD = Regex("""[A-Za-z]+(?:_[A-Za-z]+)*""")

private val STATUS = Regex("""\d{3}""")

/** How BeSave's own exceptions say what a service answered. */
private val REFUSAL = Regex("""(?:Enable Banking|Gmail|GitHub|Remote files) answered (\d{3})\b *(.*)""", RegexOption.DOT_MATCHES_ALL)
private val NONSENSE = Regex("""The answer from (?:Enable Banking|Gmail) makes no sense: (.*)""")

private fun refusalIn(message: String): String? =
    (REFUSAL.matchEntire(message) ?: NONSENSE.matchEntire(message))?.groupValues?.drop(1)
        ?.filter { STATUS.matches(it) || WORD.matches(it) }?.joinToString(":")?.ifEmpty { null }
