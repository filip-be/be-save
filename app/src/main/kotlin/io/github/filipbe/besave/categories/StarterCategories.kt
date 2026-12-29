package io.github.filipbe.besave.categories

import io.github.filipbe.besave.ledger.BESAVE
import io.github.filipbe.besave.ledger.Ledger
import java.time.Instant

const val INCOME_GROUP_ID = "przychody"

/** The starter Category for Expenses that fit nowhere else. */
const val OTHER_CATEGORY_ID = "inne"

/** The starter Category for Incomes that fit nowhere else. */
const val OTHER_INCOME_CATEGORY_ID = "inne-przychody"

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
        category("inne", OTHER_CATEGORY_ID, "Inne"),
        category(INCOME_GROUP_ID, "wynagrodzenie", "Wynagrodzenie"),
        category(INCOME_GROUP_ID, "odsetki", "Odsetki"),
        category(INCOME_GROUP_ID, OTHER_INCOME_CATEGORY_ID, "Inne przychody"),
    ),
)

/** What belongs in the starter Categories, by their ids, until a User changes it. Unlike the list above, these can change. */
val STARTER_TEXTS = mapOf(
    "czynsz" to "wspólnota, spółdzielnia, wynajem",
    "prad-i-gaz" to "dostawcy energii i gazu",
    "internet-i-telefon" to "operatorzy, abonament",
    "wyposazenie" to "meble, narzędzia, sklepy budowlane",
    "zakupy-spozywcze" to "supermarkety, piekarnie, sklepy spożywcze",
    "restauracje" to "restauracje, bary, kawiarnie, jedzenie na dowóz",
    "paliwo" to "stacje paliw",
    "bilety" to "pociągi, autobusy, komunikacja miejska",
    "serwis-auta" to "warsztaty, części samochodowe",
    "lekarz" to "przychodnie, dentysta, badania",
    "leki" to "apteki, suplementy",
    "ubrania" to "odzież i buty",
    "kosmetyki" to "drogerie, perfumerie",
    "prezenty" to "kwiaty, upominki, karty podarunkowe",
    "hobby" to "sport, książki, gry, modele",
    "wyjscia" to "kino, teatr, koncerty",
    "podroze" to "hotele, noclegi, samoloty",
    "subskrypcje" to "serwisy streamingowe, aplikacje",
    OTHER_CATEGORY_ID to "wszystko, co nie pasuje gdzie indziej",
    "wynagrodzenie" to "pensja, premia, umowa zlecenie",
    "odsetki" to "odsetki z kont, lokat i obligacji",
    OTHER_INCOME_CATEGORY_ID to "wszystko, co nie pasuje gdzie indziej",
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
