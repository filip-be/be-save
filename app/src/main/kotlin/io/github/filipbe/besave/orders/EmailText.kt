package io.github.filipbe.besave.orders

/** What they hold is never shown. */
private val HIDDEN = setOf("script", "style", "title")

/** Where a page begins a new line. */
private val BREAKS = setOf("br", "p", "div", "tr", "td", "th", "li", "table", "hr", "h1", "h2", "h3", "h4", "h5", "h6")

private val SPACE = Regex("""[\s\p{Z}]+""")
private val ENTITY = Regex("""&(#\d{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{1,10});""")
private val NAMED_CHARACTERS = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "oacute" to "ó", "Oacute" to "Ó",
    "ndash" to "–", "mdash" to "—", "bdquo" to "„", "ldquo" to "“", "rdquo" to "”", "hellip" to "…", "times" to "×", "zwnj" to "",
)

/** The lines that an [email] shows, in each way to read them. Which one is right depends on how the sender writes. */
fun waysToRead(email: Email): List<List<String>> = listOfNotNull(
    email.html?.let(::linesOf),
    email.html?.let { linesOf(it.replace('\n', ' ')) },
    email.plain?.lines()?.map(::cleanLine)?.filter { it.isNotEmpty() },
)

/** The text of a page, without anything that it would load or run. */
fun linesOf(html: String): List<String> {
    val text = StringBuilder()
    read(html, onText = { text.append(it) }, onBreak = { text.append('\n') })
    return text.lines().map { cleanLine(withoutEntities(it)) }.filter { it.isNotEmpty() }
}

/** What a page tells programs, as JSON-LD. */
fun structuredDataIn(html: String): List<String> {
    val found = mutableListOf<String>()
    read(html, onHidden = { tag, content -> if ("application/ld+json" in tag) found += content })
    return found
}

/** Goes through a page once, from start to end, however broken it is. */
private fun read(html: String, onText: (String) -> Unit = {}, onBreak: () -> Unit = {}, onHidden: (tag: String, content: String) -> Unit = { _, _ -> }) {
    /** Where [text] is next, or the end of the page. */
    fun find(text: String, from: Int) = html.indexOf(text, from, ignoreCase = true).let { if (it < 0) html.length else it }

    var at = 0
    while (at < html.length) {
        val start = find("<", at)
        onText(html.substring(at, start))
        if (html.startsWith("<!--", start)) {
            at = find("-->", start) + 3
            continue
        }
        if (html.getOrNull(start + 1)?.let { it.isLetter() || it in "/!?" } == false) {
            onText("<") // Only a sign.
            at = start + 1
            continue
        }
        val end = find(">", start)
        val tag = html.substring(start, end).removePrefix("<")
        val name = tag.removePrefix("/").takeWhile(Char::isLetterOrDigit).lowercase()
        at = end + 1
        if (name in BREAKS) onBreak()
        if (name in HIDDEN && !tag.startsWith("/") && at < html.length) {
            val close = find("</$name", at)
            onHidden(tag, html.substring(at, close))
            at = close
        }
    }
}

/** With the characters that `&quot;` and the like mean. */
fun withoutEntities(text: String): String = ENTITY.replace(text) { match ->
    val name = match.groupValues[1]
    val code = when {
        name.startsWith("#x", ignoreCase = true) -> name.drop(2).toInt(16)
        name.startsWith("#") -> name.drop(1).toInt()
        else -> return@replace NAMED_CHARACTERS[name] ?: match.value
    }
    if (Character.isValidCodePoint(code)) String(Character.toChars(code)) else ""
}

/** One [line] without what nobody can see, such as characters that turn the direction of the text, or half ones. */
fun cleanLine(line: String): String = line.replace(SPACE, " ")
    .filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }
    .trim().toByteArray().decodeToString()

/** More would only be slow to show. */
private const val LONGEST_TO_SHOW = 20_000

/** The [email] as plain text for a User. */
fun readableText(email: Email): String =
    (email.plain?.lines()?.map(::cleanLine)?.filter { it.isNotEmpty() }?.ifEmpty { null } ?: linesOf(email.html.orEmpty())).joinToString("\n").take(LONGEST_TO_SHOW)
