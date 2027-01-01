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

/** The Income Group. All others are for Expenses. */
val CategoryGroup.isForIncome get() = id == INCOME_GROUP_ID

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
    /** Null as long as no User has said it, see [Category.description]. */
    val whatBelongs: String? = null,
) : Version

/** What belongs in it, in the Users' words, or what BeSave says about a starter Category. Empty if nobody said it. */
val Category.description: String get() = whatBelongs ?: STARTER_TEXTS[id].orEmpty()

/** The names are shared by all Users and are mostly Polish, whatever the phone's language. */
val byName: Comparator<Any> = Collator.getInstance(Locale.forLanguageTag("pl"))

/** Whether new Expenses or Incomes can use it. */
fun Ledger.isActive(categoryId: String) = categories[categoryId]?.retired == false

fun Ledger.sortedGroups() = groups.values.sortedWith(compareBy(byName) { it.name })

fun Ledger.categoriesIn(group: CategoryGroup) =
    categories.values.filter { it.groupId == group.id }.sortedWith(compareBy(byName) { it.name })

/** The Categories a new Expense or Income can use, by group. A group without any is left out. */
fun Ledger.pickableCategories(forIncome: Boolean): Map<CategoryGroup, List<Category>> = sortedGroups()
    .filter { it.isForIncome == forIncome }
    .associateWith { group -> categoriesIn(group).filterNot { it.retired } }
    .filterValues { it.isNotEmpty() }
