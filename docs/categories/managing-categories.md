# Managing categories

Users want totals that match how they think about their money, and that changes over time.

## How it works

Categories sit in Category Groups. The Ledger starts with the list below. Users can add groups and Categories, rename them, move a Category to another group, retire a Category and bring it back.

Wherever a User picks a Category, each group in the list also offers to add one. The new Category is picked at once, and everything filled in before stays.

A Category can say what belongs in it, such as "karma, żwirek, weterynarz" for "Kot". The starter Categories come with such a text, and Users can change it. For a new Category for Expenses, BeSave offers kinds of shops that fit its name, and the User taps those that belong there. That needs [the model](../banks/suggestions.md#the-model) on the phone. Without it, the User only types. On phones that have Gemini Nano, such as the Pixel 9, BeSave can also draft the text on the phone as long as there is none, also for a Category that already exists, and the User changes it as needed before saving. Everyone gets the saved text, whatever their phone. [Suggestions](../banks/suggestions.md) go by this text. Without one, they go by the name of the Category and the Merchants already in it.

| Category Group | Categories |
| --- | --- |
| Dom | Czynsz, Kredyt hipoteczny, Opłaty eksploatacyjne, Internet i telefon, Ubezpieczenie, Sprzątanie, Wyposażenie |
| Jedzenie | Zakupy spożywcze, Na gramy, Restauracje |
| Transport | Paliwo, Bilety, Serwis auta, Leasing auta |
| Zdrowie | Lekarz i kosmetyczka, Leki |
| Osobiste | Ubrania i obuwie, Kosmetyki, Elektronika, Szkolenia i egzaminy, Prezenty |
| Rozrywka | Hobby, Wyjścia, Subskrypcje |
| Wakacje | Bilety lotnicze, Noclegi |
| Pies | Weterynarz, Karma i akcesoria |
| Inne | Inne |
| Przychody | Wynagrodzenie, Odsetki, Inne przychody |

Przychody is the Income Group. Its Categories are for Income, and all others are for Expenses.

<img src="managing-categories.png" width="260" alt="Category Groups with their Categories, and a button to add one to each group">

## Rules

- All Users share one list. Its names do not follow the phone's language.
- Renaming or moving a Category also changes how past Transactions appear.
- A Category cannot move into or out of the Income Group, because that would turn past Expenses into Income or the other way round.
- The kinds of shops and the texts of the starter Categories are in Polish, like the names, whatever the phone's language.
- An emptied text stays empty, also for a starter Category.
- Categories are never deleted, only retired. Category Groups can be neither. A group without active Categories is not offered for new Expenses.
- A name cannot be empty or repeat another group, or another Category in the same group.
- A Category added while picking one stays, even if the User then leaves the form without saving.
- If Users add the same name while offline, each addition stays, and a User can rename or retire the extra ones.

## References

- [Scenarios](managing-categories.feature)
- Code: [categories](../../app/src/main/kotlin/io/github/filipbe/besave/categories)
