---
status: proposed
---

# Suggest with a small decision model on the phone

Picking a Category for each new Merchant is most of the work in BeSave. Names of Polish shops, transfers and products say enough for a language model, but what the Users spend their money on should not leave their phones. So BeSave asks Basal 2.0 Mini, a model of 1.5 billion parameters that knows Polish, with llama.cpp on the phone. BeSave gives it a question with options, and reads only how likely each option is. It never writes text of its own, so it cannot invent a Category, and BeSave can tell when it is not sure.

The decision is accepted once a trial on the Users' phones has been right for at least 80% of their own Merchants, in under ten seconds each.

## Considered Options

Tried on a PC with 94 made-up names and products, and the 18 Categories for Expenses that BeSave started with then:

| Model | Size | Right | Among the first three |
| --- | --- | --- | --- |
| Basal 2.0 Mini | 1.2 GB | 81, and 86 once its questions were reworded | 83, and then 88 |
| EmbeddingGemma 2 | 165 MB | 71 | 79 |
| Basal Pico | smaller | 45 | 62 |

- **EmbeddingGemma 2** compares texts and is far lighter, but takes food for medicine. It stays the way out if the phones are too slow.
- **Gemini Nano**, which some phones have: Google's Decisions API needs [Gemini Nano v4](https://developers.google.com/ml-kit/genai/decision/android), and so a Pixel 10 or newer among Google's phones. The Users' phones are older. It also takes at most 26 options for a question. BeSave uses Gemini Nano only to draft [what belongs in a Category](../categories/managing-categories.md), where it is there.
- **A model in the cloud**: better answers, but the payments would go to another company, and there would be a key to protect and a bill to pay.
- **Only rules and lists of shops**: they need no model, but know no small shop, no landlord and no product.

## Consequences

- Of the made-up cases, none of the 58 where the model was at least 90% sure was wrong. So only those can be accepted with one tap, and a User agrees to each. The trial with the Users' own decisions sets the limit again.
- Of 75 made-up payments, it recognised 16 of 25 marketplaces and Payment Services, and took one of 50 shops for one. So it only proposes to always ask about a new Merchant.
- It cannot tell money back from a shop from an Income: it was at least 90% sure about 13 of 30 made-up refunds, always with the Category for all that fits nowhere else. So nothing in that Category is ever sure.
- The model is only as good as the texts that say what belongs in each Category. Without them, it was right in 73 cases instead of 81.
- The Categories that BeSave starts with became 28 for Expenses, with new texts. Of 188 other names of shops, firms and people, the model was right in 164, and in 153 of 158 once it also knew the kind of shop. None of the 201 where it was at least 90% sure was wrong.
- Each Category has only about 50 characters in a question for its name and text, however many there are.
- More Categories take more time, because all of them are in each question. How many they want to keep is up to the Users. On a PC, with 25 of the starter Categories and then made-up ones, asked about well-known shops by their names only:

  | Categories | Length in tokens | Seconds | Right |
  | --- | --- | --- | --- |
  | 25 | 450 | 2.6 | 18 of 21 |
  | 35 | 610 | 3.3 | 24 of 27 |
  | 60 | 1,030 | 5.2 | 27 of 30 |
  | 120 | 1,920 | 12 | 10 of 10 |
  | 155 | 2,420 | 18 | 8 of 10 |
  | 255 | 3,890 | 39 | 4 of 10 |

  None of the wrong ones was at least 90% sure. 255 are the most that it was trained for. Such a question takes 190 MB of memory on top of the model, and one with 25 takes 80.
- It takes 1.2 GB on the phone and more than a gigabyte of memory while it works, so BeSave asks in the background and frees it afterwards.
- It is a file of its own in a GitHub release, not a part of the app. Without it, everything else works.
- BeSave has native code now, which it builds itself from a fixed version of llama.cpp.
- The wording of the questions was measured. Whoever changes it, or the model, has to measure again.
