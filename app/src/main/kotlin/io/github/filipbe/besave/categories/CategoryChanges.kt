package io.github.filipbe.besave.categories

import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.newId
import io.github.filipbe.besave.ledger.nextSavedAt
import java.time.Instant
import java.time.temporal.ChronoUnit

sealed interface NameProblem {
    data object Missing : NameProblem

    /** [name] is written as in the Ledger, which may differ in case from what the User typed. */
    data class Taken(val name: String, val group: CategoryGroup?) : NameProblem
}

/** What is wrong with the name of a new group, or with the new name of the [renamed] one. */
fun Ledger.groupNameProblem(name: String, renamed: CategoryGroup? = null): NameProblem? {
    if (name.isBlank()) return NameProblem.Missing
    return groups.values
        .find { it.id != renamed?.id && it.name.equals(name.trim(), ignoreCase = true) }
        ?.let { NameProblem.Taken(it.name, group = null) }
}

/** What is wrong with the name of a new Category in [group], or of the [edited] one that is renamed or moved there. */
fun Ledger.categoryNameProblem(name: String, group: CategoryGroup, edited: Category? = null): NameProblem? {
    if (name.isBlank()) return NameProblem.Missing
    return categoriesIn(group)
        .find { it.id != edited?.id && it.name.equals(name.trim(), ignoreCase = true) }
        ?.let { NameProblem.Taken(it.name, group) }
}

/** The groups a Category in [group] can be in. Moving into or out of the Income Group would turn Expenses into Income. */
fun Ledger.groupsOnTheSideOf(group: CategoryGroup) = sortedGroups().filter { it.isForIncome == group.isForIncome }

// Each function returns the new version, to be added to the Ledger.

fun addGroup(name: String, user: String, now: Instant) = Ledger(
    groupVersions = setOf(CategoryGroup(newId(), newId(), replaces = null, name.trim(), user, now.truncatedTo(ChronoUnit.MILLIS)))
)

fun Ledger.renameGroup(group: CategoryGroup, name: String, user: String, now: Instant) = Ledger(
    groupVersions = setOf(
        group.copy(
            version = newId(),
            replaces = group.version,
            name = name.trim(),
            savedBy = user,
            savedAt = groupVersions.nextSavedAt(group.id, now),
        )
    )
)

fun addCategory(name: String, group: CategoryGroup, user: String, now: Instant, id: String = newId()) = Ledger(
    categoryVersions = setOf(
        Category(
            id = id,
            version = newId(),
            replaces = null,
            groupId = group.id,
            name = name.trim(),
            retired = false,
            savedBy = user,
            savedAt = now.truncatedTo(ChronoUnit.MILLIS),
        )
    )
)

/** Renames a Category, moves it to another group, or both. */
fun Ledger.editCategory(category: Category, name: String, group: CategoryGroup, user: String, now: Instant) =
    saveCategory(category.copy(name = name.trim(), groupId = group.id), user, now)

fun Ledger.retireCategory(category: Category, user: String, now: Instant) =
    saveCategory(category.copy(retired = true), user, now)

fun Ledger.bringBackCategory(category: Category, user: String, now: Instant) =
    saveCategory(category.copy(retired = false), user, now)

private fun Ledger.saveCategory(edited: Category, user: String, now: Instant) = Ledger(
    categoryVersions = setOf(
        edited.copy(
            version = newId(),
            replaces = edited.version,
            savedBy = user,
            savedAt = categoryVersions.nextSavedAt(edited.id, now),
        )
    )
)
