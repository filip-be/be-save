package io.github.filipbe.besave.transactions

/**
 * The [used] Merchants or Payers whose names contain what the User [typed], the most used first.
 * Names that differ only in case count as one, which gets its most used spelling.
 */
fun suggestedNames(used: List<String>, typed: String): List<String> {
    if (typed.isBlank()) return emptyList()
    return used
        .filter { it.contains(typed.trim(), ignoreCase = true) }
        .groupBy { it.lowercase() }.values
        .sortedByDescending { it.size }
        .take(5)
        .map { spellings -> spellings.groupingBy { it }.eachCount().maxBy { it.value }.key }
}
