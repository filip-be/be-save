@file:UseSerializers(InstantAsText::class)

package io.github.filipbe.besave.categories

import io.github.filipbe.besave.ledger.InstantAsText
import io.github.filipbe.besave.ledger.Ledger
import io.github.filipbe.besave.ledger.Version
import java.text.Collator
import java.time.Instant
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers

@Serializable
data class CategoryGroup(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    val name: String,
    override val savedBy: String,
    override val savedAt: Instant,
) : Version

@Serializable
data class Category(
    override val id: String,
    override val version: String,
    override val replaces: String?,
    val groupId: String,
    val name: String,
    val retired: Boolean,
    override val savedBy: String,
    override val savedAt: Instant,
) : Version

/** The names are shared by all Users and are mostly Polish, whatever the phone's language. */
private val byName = Collator.getInstance(Locale.forLanguageTag("pl"))

fun Ledger.sortedGroups() = groups.values.sortedWith(compareBy(byName) { it.name })

fun Ledger.categoriesIn(group: CategoryGroup) =
    categories.values.filter { it.groupId == group.id }.sortedWith(compareBy(byName) { it.name })

/** The Categories a new Expense can use, by group. A group without any is left out. */
fun Ledger.pickableCategories(): Map<CategoryGroup, List<Category>> = sortedGroups()
    .associateWith { group -> categoriesIn(group).filterNot { it.retired } }
    .filterValues { it.isNotEmpty() }
