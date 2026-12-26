package io.github.filipbe.besave.categories

import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Ledger
import java.time.Instant

const val INCOME_GROUP_ID = "przychody"

/**
 * What every new Ledger begins with. All phones create the same versions, so together they end up with one list,
 * and any later edit wins. Never change these, because Ledgers already contain them.
 */
val starterLedger = Ledger(
    groupVersions = setOf(
        group("dom", "Dom"),
        group("jedzenie", "Jedzenie"),
        group("transport", "Transport"),
        group("zdrowie", "Zdrowie"),
        group("osobiste", "Osobiste"),
        group("rozrywka", "Rozrywka"),
        group("inne", "Inne"),
        group(INCOME_GROUP_ID, "Przychody"),
    ),
    categoryVersions = setOf(
        category("dom", "czynsz", "Czynsz"),
        category("dom", "prad-i-gaz", "Prąd i gaz"),
        category("dom", "internet-i-telefon", "Internet i telefon"),
        category("dom", "wyposazenie", "Wyposażenie"),
        category("jedzenie", "zakupy-spozywcze", "Zakupy spożywcze"),
        category("jedzenie", "restauracje", "Restauracje"),
        category("transport", "paliwo", "Paliwo"),
        category("transport", "bilety", "Bilety"),
        category("transport", "serwis-auta", "Serwis auta"),
        category("zdrowie", "lekarz", "Lekarz"),
        category("zdrowie", "leki", "Leki"),
        category("osobiste", "ubrania", "Ubrania"),
        category("osobiste", "kosmetyki", "Kosmetyki"),
        category("osobiste", "prezenty", "Prezenty"),
        category("rozrywka", "hobby", "Hobby"),
        category("rozrywka", "wyjscia", "Wyjścia"),
        category("rozrywka", "podroze", "Podróże"),
        category("rozrywka", "subskrypcje", "Subskrypcje"),
        category("inne", "inne", "Inne"),
        category(INCOME_GROUP_ID, "wynagrodzenie", "Wynagrodzenie"),
        category(INCOME_GROUP_ID, "odsetki", "Odsetki"),
        category(INCOME_GROUP_ID, "inne-przychody", "Inne przychody"),
    ),
)

private fun group(id: String, name: String) = CategoryGroup(
    id = id,
    version = "starter-$id",
    replaces = null,
    name = name,
    savedBy = BESAVE,
    savedAt = Instant.EPOCH,
)

private fun category(groupId: String, id: String, name: String) = Category(
    id = id,
    version = "starter-$id",
    replaces = null,
    groupId = groupId,
    name = name,
    retired = false,
    savedBy = BESAVE,
    savedAt = Instant.EPOCH,
)
