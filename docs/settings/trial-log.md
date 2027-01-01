# Trial log

BeSave decides by numbers that only real use can give, such as how likely a [Suggestion](../banks/suggestions.md) has to be before it counts as sure. While a User tries BeSave out, a log collects these numbers, how long everything takes and what fails. The User then hands it to whoever changes BeSave.

It is here only for the trial, and [goes away](#how-to-remove-it) once its results are used.

## How it works

In the settings, the User switches on "Record a trial log". From then on BeSave writes it into a file on the phone. "Read it first" opens the file, and "Share the log" gives it to an app that the User picks, with Android's own menu.

<img src="trial-log.png" width="260" alt="The settings with the trial log switched on, and the buttons to share it and to read it first">

## Rules

- It is off until the User switches it on, and belongs to one phone. It is not part of the Ledger.
- BeSave never sends it anywhere by itself.
- Switching it off deletes it, and so does signing out. So share it before either.
- It holds nothing personal: no names of Merchants, Payers, Users, banks or Bank Accounts, no amounts, no account numbers, nothing that banks or emails wrote, no search texts, addresses, keys or messages of errors. The code cannot write a text into it, only numbers, times and words of BeSave's own.
- Payments and Merchants get running numbers. Starter Categories appear with their id, such as `zakupy-spozywcze`, and those that Users added as `own-1`, `own-2` and so on.
- It does say when the User used BeSave, how many payments there are, in which Category they put Merchant 12, and the model of the phone.
- Recording never gets in the User's way. If the log cannot be written, BeSave goes on without it.
- What was written stays there if Android ends the app.
- It ends at 8 MB. The questions to the model end at 4 MB already, because they are the most.

## The lines

Each line is a time on the phone's clock, an event and any number of `fact=value`, without spaces inside a value:

```
2026-12-29T18:03:11.123 ended work=question n=41 ms=2310 options=18 chars=812
```

Facts that are not known are left out. A failure is written as `failed=BankException:429:ASPSP_RATE_LIMIT_EXCEEDED`, the kind of the error with the code of the answer and that of the service. What caused it follows after `<`.

### The app and the phone

| Event | What it says |
| --- | --- |
| `started` | The app started, or the log was switched on: `version`, `build`, `phone`, `android`, all memory and what is free (`memory-mb`, `free-mb`). An empty line comes before it. |
| `last-exit` | Why the app ended the time before, as Android tells after a start: `at`, `reason` (such as `low-memory`, `crash-native`, `anr`, `user-requested`), `status`, `importance` (100 is in sight, 400 is in the background), `used-mb`. The same `at` twice is the same end. |
| `crashed` | `failed`, and the `place` in the code. |
| `lost` | A mistake in the log itself: a line is missing here. |

### How long things take

`began` and `ended` have the `work` and the same `n`, which counts from 1 with each start. `began` says how much memory is free, and `ended` how many `ms` it took, and `failed=…` or `stopped=yes` if it did not get to its end. **If there is no `ended` before the next `started`, the app ended in the middle of it.**

| `work` | What it is |
| --- | --- |
| `sync` | Exchanging the Ledger with the other phones |
| `import` | An Import from all banks, with one `read-account` for each Bank Account |
| `find-orders` | Looking for Orders in Gmail, with one `search-gmail` for each page of results and one `read-email` for each email |
| `download-model` | How it ended is in the `model` line after it |
| `load-model` | Loading the model into the memory. It is part of the first `question` after it began. |
| `question` | One question to the model, with the number of `options` and of `chars` in it. 2 `options` ask whether it was spent or is a product, 3 whether it is a Payment Service, and more ask for a Category. |
| `suggest` | All questions from loading the model to freeing its memory |

`read-account`, `search-gmail` and `read-email` have only an `ended`.

### Banks, Gmail and the model

They are written when something about them changes.

| Event | What it says |
| --- | --- |
| `bank-login` | The bank's page led back: `has-code`, `cancelled`, `error`. |
| `banks` | The Bank `connections`, how many are `over`, their `accounts`, how many are `imported`, `days-left` of the one that ends first. `problem` and `failed` if the last thing did not work. |
| `gmail` | `state` (`connected`, `ended` by Google, `not-connected`), `problem` and `failed`. `ApiException:10` means that Google does not know this app's signature. `problem=not-connected` without `failed` means that the User gave up. |
| `model` | After a download: `ready`, or `loaded-mb` and `failed`. |

### Emails

| Event | What it says |
| --- | --- |
| `emails` | A search about one `payment`. `service` is who wrote, `any` for a payment without a name, or `shops` for all senders. How many emails were `found`, `read` and `unreadable`. `seller` is `found` (saved as its Order), `in-doubt` (the User has to say), `unreadable` or `missing`. |
| `products` | How many `products` BeSave found in the `emails` of shops about a `payment`. |
| `picked-email` | The User said that an email belongs to a `payment`, or kept its `products`. |

### Suggestions

| Event | What it says |
| --- | --- |
| `waiting` | How many `payments` wait `of` all imported ones, in how many `reviews`, how many of these have a Suggestion (`suggested`) and how many are `sure`. |
| `accepted` | The User accepted Suggestions in the list: how many were `listed`, and how many were `accepted`. A `decided` for each follows. |
| `decided` | One Suggestion and what the User saved, see below. |
| `corrected` | The User changed something that was saved before, `by` a `user` or by `besave` itself: how many `payments` of a `merchant` went `from` one Category or kind `to` another. |
| `merchant-changed` | The next payments of a `merchant` go `from` one Category `to` another. |

A `decided` says:

| Fact | What it says |
| --- | --- |
| `merchant`, `payment` | The numbers. `payment` is there only if it was decided one by one. |
| `payments`, `decided` | How many the Suggestion covers, and how many the User decided with it |
| `way` | `out` or `in` |
| `suggested` | `expense`, `income`, `refund`, `own-transfer`, `always-ask`, or `none` if there was no Suggestion |
| `sure` | Whether BeSave was sure |
| `rule` | Why it could not be sure, whatever the model said: `no-amount`, `always-ask`, `no-merchant`, `name-in-doubt`, `fits-nowhere-else`, `perhaps-refund`, `others-with-same-name`, `review-asks`. If it was not sure and there is no `rule`, a probability was too low, `first` and `by-name` differ, or several Expenses fit the Refund. |
| `basis` | What it goes by: for the model `name`, `order` or `shop-email`, and without it `refund-notice`, `same-merchant` (a Refund) or `same-account` (an Own Transfer) |
| `kind` | How likely the model found it that this is an Expense or Income, or an Own Transfer, whichever was suggested. It is what `SURE_KIND` is compared with. It is missing if an email says that it was spent. |
| `first`, `second`, `third` | The three Categories with their probabilities. `first` is what `SURE_CATEGORY` is compared with. |
| `by-name` | What the name alone says, if `basis` is `shop-email`. Both have to agree and be likely enough. |
| `is-service` | How likely it is a marketplace or a Payment Service. Above 0.5, BeSave suggests to always ask. |
| `gone` | The Suggestion had already gone away again, such as after the User added a Category |
| `saved` | What the User saved: the kind, with the Category if it has one. Also `divided`, `dismissed` and `always-ask`. |
| `answer` | `same`, `second` or `third` of the Categories, `other-category`, `other-expense` for a Refund, `other-kind` |
| `via` | `accept-many`, `one-tap`, `review`, or `one-by-one` for only one of the payments |

## What it is for

**`SURE_KIND` and `SURE_CATEGORY`** in `banks/suggesting/Suggestion.kt`. Each is the lowest probability from which on at most one in twenty was wrong. What the model suggests is sure if there is no `rule` and:

- for an Own Transfer, if `kind` reaches `SURE_KIND`. Its Categories do not matter.
- for an Expense or Income, if `kind` reaches `SURE_KIND` or is missing, and `first` reaches `SURE_CATEGORY`. With `basis=shop-email`, `by-name` must also name the same Category and reach `SURE_CATEGORY`.

To find both:

1. Take the `decided` lines that have `kind` or `first`. The others come from rules without the model (`basis` `refund-notice`, `same-merchant` or `same-account`), and no threshold changes them.
2. Leave out lines with a `rule`, because no threshold makes them sure. Those with `fits-nowhere-else` and `perhaps-refund` are often wrong and would raise the thresholds for nothing. If too few lines are left, those with `no-merchant`, `name-in-doubt`, `others-with-same-name` and `review-asks` still show how good the model is.
3. Leave out lines with `via=one-by-one` and `payments` above 1. The User took one payment out, and the others get a line of their own. The last one has `payments=1` and stays.
4. Put in what the User corrected. Look for later `corrected` lines with `by=user`, the same `payment` or else the same `merchant`, and a `from` that is the `saved` of the line. If their `payments` add up to at least its `decided`, the last `to` counts in place of `saved`. If they are fewer, only those were different, and the line stays as it is. `by=besave` is about later payments that BeSave put there by itself, and says nothing about the Suggestion.
5. For `SURE_KIND`, take the lines with `kind`, without those with `saved` `dismissed` or `deleted`. It was right if `suggested` and `saved` are the same kind, where `divided` and `always-ask` count as `expense`, because the money was spent. `answer` does not know that, and says `other-kind` for them. An Income that was a Refund was wrong.
6. For `SURE_CATEGORY`, take the lines with `suggested` and `saved` both `expense` or both `income`. It was right if `saved` has the Category in `first`, and its probability is that of `first`. With `basis=shop-email`, use only the lines where `by-name` names the same Category as `first`, and take the lower of the two probabilities. Leave out lines with `gone` if the User had just added the Category in `saved`, because the model could not choose it.
7. Check both together: of the Expenses and Incomes that the new thresholds make sure, also at most one in twenty may be wrong in its kind or Category. Leave out `divided`, `always-ask`, `dismissed`, `deleted` and the `gone` lines that step 6 leaves out, because no threshold can foresee them. If it is more, raise the threshold that lets the mistakes through. Report separately how many `divided` and `always-ask` would have been sure: accepting them would have been a mistake, but only another rule could prevent it.

A threshold needs at least 20 lines that reach it. With fewer, do not go below 0.9, and only raise it if there are mistakes above it.

Each line counts once, however many `payments` it has. See whether it is different for those with many, and for each `basis` and `way`, because one can be much worse than the others. `accept-many` and `one-tap` are always `same`, so they count as right only as far as the User looked before agreeing. Ask them.

**The rules.** A `rule` that is often there with `answer=same` costs the Users taps for nothing. If one never saves them from a mistake, it may go.

**The speed.** The `ms` of `question`, `load-model` and a whole `suggest`, together with `free-mb` and `last-exit`, say whether the model is worth its time and memory on that phone.

**What failed.** The lines with `failed`, `problem` or `stopped`, those that began and never ended, and `emails` with `seller=unreadable`.

What it cannot tell, the User has to say: what an unreadable email looked like, whether a name was missing or misleading, what a bank or Google showed on its own page, and how it felt to use.

## How to remove it

Reverting the pull request that added it is the shortest way. If that no longer works, delete:

- the folder `settings/triallog` of the app and of its tests, and `res/xml/trial_log_files.xml`
- the `<provider>` in `AndroidManifest.xml`, and the texts `trial_log…` in both `strings.xml`
- every line with `TrialLog`, `RecordedModel` or `Work.` that the compiler then complains about. They only watch: what is inside `TrialLog.timed(…) { }` stays, and `.also { TrialLog… }` goes. They are in `MainActivity`, `BeSaveViewModel`, `LedgerScreens`, `banks/importing/Import`, `banks/suggesting/{LlamaModel,ShopProducts,Suggesting}`, `orders/{Gmail,OrderSearch}`, and in the tests `WholeAppTest` and `DocsScreenshots`
- in `banks/suggesting/Suggestion.kt`, `OpenQuestion` can become a `Boolean` again, and `waitingInDoubt` a part of `findSuggestions`
- this page with its scenarios and screenshot, its link in the [README](README.md) of the settings, "Trial log" in `CONTEXT.md`, and what `docs/privacy.html` says about it. Then draw the screenshots again, because the switch is on the one of the settings

Phones that still have a log keep it in `trial-log/` and `trial-log-numbers.json` until BeSave is uninstalled. So switch it off before the update.

## References

- [Scenarios](trial-log.feature)
- Code: [settings/triallog](../../app/src/main/kotlin/io/github/filipbe/besave/settings/triallog)
