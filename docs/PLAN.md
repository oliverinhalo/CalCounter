# CalCounter plan

A fast, accurate calorie tracker for Android, designed around the Galaxy S26 Ultra and UK food.

## What it has to fix

| Problem in Samsung Health | What CalCounter does |
| --- | --- |
| No idea if a weight is cooked or uncooked | One result per food with a **Raw / Cooked** switch. Each state uses its own measured values, and the other state's weight is always shown ("75 g dry = about 218 g cooked"). Every diary line says which was used. |
| Can't find food, even by exact name | An on-device database of UK products and staple foods. Exact names rank first, word order doesn't matter, spelling mistakes are corrected. |
| Slow | Search and barcodes run on the phone. The network is only used when something isn't found locally. |
| Unreliable | Works offline. The diary is stored locally and Health Connect sync retries by itself. |

## Principles

1. **Never hide a guess.** Measured, label, converted and estimated values are labelled as such.
2. **As few taps as possible.** One tap for anything eaten before, one line for a whole meal. Amount, unit and state are remembered.
3. **Grams are the truth.** Spoons, handfuls and chunks always show their gram value and can be recalibrated. Where a restaurant doesn't say what its food weighs, the food is counted in portions and no weight is made up.
4. **Diary entries are snapshots.** Correcting a food only changes past days when that's asked for. What is logged again always takes the current figures.
5. **Ask, don't assume.** Oil, salt and pepper are only added once a cooking method is chosen, and basting butter and sauces only when picked. Values measured on fried food never get the oil twice.
6. **One thing at a time.** A page shows what the next tap needs. Details and explanations open from a line that says in a few words what is behind it.

## Data

- **Staples:** McCance & Widdowson's Composition of Foods 2021 (UK government, Open Government Licence). Raw and cooked rows are grouped into one food.
- **Dishes and drinks nobody has measured:** worked out in `tools/staples.txt` from what is in them, or taken from the USDA Food and Nutrient Database for Dietary Studies or the middle of what such products have on their packs. The app says "Worked out from typical recipes or packs".
- **Foods that many brands sell and no food table lists,** such as passata, macarons and halloumi fries: the middle of all packs with that name, every brand counting once. The build stops at a name that packs use for quite different foods.
- **Products:** Open Food Facts, UK products with complete and self-consistent nutrition (ODbL). Live lookup covers anything missing.
- **Restaurant chains:** what 20 UK chains published online in 2024, collected by the University of Oxford (CC BY). `tools/read_menus.py` turns the dataset into `tools/menus.tsv`, and `tools/add_menus.py` adds that to the database.
- `tools/build_food_db.py` builds `app/src/main/assets/foods.db` reproducibly. Search sorts by its small table `search_order`, and reads only the foods it shows from the large one.
- `tools/group_foods.py` finds the 14,700 products that are just another brand or kind of an everyday food. They share its row in searches, and the food counts towards the higher end of them.

## Structure

- `:domain` is pure Kotlin with no Android code: nutrition maths, cooking states, measures, label parsing, link parsing, search ranking. Fully unit tested.
- `:app` holds storage, camera, Health Connect, photo estimation and the Compose UI.

## Features

- [x] Diary with meals, daily totals and goals
- [x] Offline search with ranking and spelling correction, which knows from the first letters what is eaten most (`MostEaten`)
- [x] The search follows a meal while it is typed: the last word becomes what goes with the food before it, and an amount alone lists what is usually had like that (`TypedMealReader`, `HalfTyped`)
- [x] Whole meals from one typed or spoken line, with amounts, also by names such as "full English" or "Christmas dinner with all the trimmings"
- [x] A usual helping for every food that was never logged, where a serving printed on the pack only counts if it is believable
- [x] Food of 20 restaurant chains with the chains' own figures, in the sizes they sell
- [x] Food from any other restaurant shown as the typical dish, and said to be that (`EatingOut`)
- [x] Anything counted by the piece, weighed by what its pack says about one, or else by the typical weight
- [x] Food added by speaking to a second icon that any assistant can open, logged at once when it's clear and shown first when it isn't
- [x] App functions for assistants on Android 16 and later: add food, water, weight and exercise, take the last thing back, today so far
- [x] The same words for everything in the diary: what's left, what's in a food, water, weight, exercise, a usual meal, undo
- [x] Amounts in the search, and one tap to log a result
- [x] Usual meals offered whole
- [x] Calories without a food, or from a menu for a whole dish, with protein, carbs and fat guessed from the typical one (`SaidCalories`)
- [x] Barcode scan
- [x] Nutrition label scan
- [x] Raw / cooked switch
- [x] Household measures with calibration
- [x] Photo estimate with weight range (on-device Gemini Nano, or Claude with own key)
- [x] Share a link from Ocado and other shops
- [x] Custom foods, saved meals, recipes with cooked pot weight
- [x] What a saved meal is made of while logging it, and its foods logged separately to change just one
- [x] Recents, favourites, copy a day
- [x] Leftovers of a dish for several servings, offered until it should be finished
- [x] Suggestions for what goes with the last food, from curated pairs and the diary, which learn from being taken or passed over
- [x] The same for a meal that is being typed, above the button that adds it. A dish has its own sides, and one main and one starch are enough (`Part`, `FoodGroup`)
- [x] Cooking methods with oil or cooking spray, salt, pepper, basting butter and sauces in proportion to the uncooked weight
- [x] Health Connect sync (Samsung Health and Google read from it)
- [x] Customisable goals, meals, units, theme, and a full or minimal view
- [x] Trends
- [x] Home screen widget and app shortcuts
- [x] Meal reminders that log the usual meal, the same in the widget, and Quick Settings tiles for the scanner and the microphone
- [x] How the week is going, and what evens it out
- [x] Sums wherever a weight is typed, and changing the amount of several foods at once
- [x] Pans and plates are remembered from those sums, and the search understands sums, ranges and shared food, also by whom it was shared with
- [x] Backup and restore, also by itself every day to a file in Google Drive or elsewhere
- [x] Updates by themselves on Wi-Fi, or from inside the app where that isn't possible, with a test that nothing is lost
- [x] A report to share after a crash or a freeze, and background failures that say so instead of closing the app
- [x] Body weight and trend, water, and exercise by hand or from Health Connect
- [x] Energy use measured from the diary and the weight trend, and a goal set from it, without the first week, when it's mostly water that changes
- [x] The foods behind a day's protein, carbs, fat, fibre, sugars, saturates and salt
- [x] The foods that gave the most energy in a week, a month or three
- [x] A month at a glance, which is also how a day is chosen
- [x] Several diary entries changed at once
- [x] Recipes from a link
- [x] Recipes from a photo of a page, a recipe card or a screenshot
- [x] Several barcodes in a row
- [x] What still fits a meal, from past meals, saved meals and regular foods, by energy and missing protein
- [x] A different energy goal on chosen days of the week
- [x] A better goal offered in the diary, with the reason, once weight or measured energy use call for one. Past days keep the goal they had
- [x] Corrections to a food reach saved meals and everything logged again, and past days on request
- [x] The app's own code compiled ahead of time by the phone, from a profile in the APK

## Releases

Every change is reviewed, tested, built and published as a GitHub release with a signed APK.
