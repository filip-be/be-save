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
 * and any later edit wins. From the first real use on, never change this list: a Ledger in use has these versions in its
 * files and keeps them, so a Category with a new id would only join the one it should replace. Users can change their own.
 */
val starterLedger = Ledger(
    groupVersions = setOf(
        group("dom", "Dom"),
        group("jedzenie", "Jedzenie"),
        group("transport", "Transport"),
        group("zdrowie", "Zdrowie"),
        group("osobiste", "Osobiste"),
        group("rozrywka", "Rozrywka"),
        group("wakacje", "Wakacje"),
        group("pies", "Pies"),
        group("inne", "Inne"),
        group(INCOME_GROUP_ID, "Przychody"),
    ),
    categoryVersions = setOf(
        category("dom", "czynsz", "Czynsz"),
        category("dom", "kredyt-hipoteczny", "Kredyt hipoteczny"),
        category("dom", "oplaty-eksploatacyjne", "Opłaty eksploatacyjne"),
        category("dom", "internet-i-telefon", "Internet i telefon"),
        category("dom", "ubezpieczenie", "Ubezpieczenie"),
        category("dom", "sprzatanie", "Sprzątanie"),
        category("dom", "wyposazenie", "Wyposażenie"),
        category("jedzenie", "zakupy-spozywcze", "Zakupy spożywcze"),
        category("jedzenie", "na-gramy", "Na gramy"),
        category("jedzenie", "restauracje", "Restauracje"),
        category("transport", "paliwo", "Paliwo"),
        category("transport", "bilety", "Bilety"),
        category("transport", "serwis-auta", "Serwis auta"),
        category("transport", "leasing-auta", "Leasing auta"),
        category("zdrowie", "lekarz-i-kosmetyczka", "Lekarz i kosmetyczka"),
        category("zdrowie", "leki", "Leki"),
        category("osobiste", "ubrania-i-obuwie", "Ubrania i obuwie"),
        category("osobiste", "kosmetyki", "Kosmetyki"),
        category("osobiste", "elektronika", "Elektronika"),
        category("osobiste", "szkolenia-i-egzaminy", "Szkolenia i egzaminy"),
        category("osobiste", "prezenty", "Prezenty"),
        category("rozrywka", "hobby", "Hobby"),
        category("rozrywka", "wyjscia", "Wyjścia"),
        category("rozrywka", "subskrypcje", "Subskrypcje"),
        category("wakacje", "bilety-lotnicze", "Bilety lotnicze"),
        category("wakacje", "noclegi", "Noclegi"),
        category("pies", "weterynarz", "Weterynarz"),
        category("pies", "karma-i-akcesoria", "Karma i akcesoria"),
        category("inne", OTHER_CATEGORY_ID, "Inne"),
        category(INCOME_GROUP_ID, "wynagrodzenie", "Wynagrodzenie"),
        category(INCOME_GROUP_ID, "odsetki", "Odsetki"),
        category(INCOME_GROUP_ID, OTHER_INCOME_CATEGORY_ID, "Inne przychody"),
    ),
)

/**
 * What belongs in the starter Categories, by their ids, until a User changes it. Unlike the list above, these can change.
 * Together with its name, each has to fit into 50 characters, or the model does not get all of it.
 */
val STARTER_TEXTS = mapOf(
    "czynsz" to "wspólnota, spółdzielnia, wynajem",
    "kredyt-hipoteczny" to "rata kredytu na mieszkanie",
    "oplaty-eksploatacyjne" to "prąd, gaz, woda, odpady",
    "internet-i-telefon" to "operatorzy, abonament",
    "ubezpieczenie" to "polisy na dom, auto i życie",
    "sprzatanie" to "środki czystości, pralnia, sprzątaczka",
    "wyposazenie" to "meble, lodówki, sklepy budowlane",
    "zakupy-spozywcze" to "supermarkety, spożywcze, alkohol",
    "na-gramy" to "sklepy spożywcze na wagę, zero waste",
    "restauracje" to "bary, puby, kawiarnie, dowóz jedzenia",
    "paliwo" to "stacje paliw",
    "bilety" to "pociągi, autobusy, komunikacja miejska",
    "serwis-auta" to "warsztaty, części, opony, myjnie",
    "leasing-auta" to "leasing i najem długoterminowy aut",
    "lekarz-i-kosmetyczka" to "przychodnie, salony urody",
    "leki" to "apteki, suplementy",
    "ubrania-i-obuwie" to "sklepy odzieżowe i obuwnicze",
    "kosmetyki" to "drogerie, perfumerie, szampony, kremy",
    "elektronika" to "sklep RTV, komputery, telefony, foto",
    "szkolenia-i-egzaminy" to "kursy, certyfikaty, uczelnie",
    "prezenty" to "kwiaty, upominki, karty podarunkowe",
    "hobby" to "sport, książki, gry, modele",
    "wyjscia" to "kino, teatr, koncerty, muzea, atrakcje",
    "subskrypcje" to "streaming, aplikacje, programy",
    "bilety-lotnicze" to "linie lotnicze, loty, lotniska",
    "noclegi" to "hotele, apartamenty, biura podróży",
    "weterynarz" to "lecznice i gabinety dla zwierząt",
    "karma-i-akcesoria" to "sklepy zoologiczne, smycze",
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
