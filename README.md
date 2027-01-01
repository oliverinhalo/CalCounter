# CalCounter

A fast, accurate calorie tracker for Android, made for the Galaxy S26 Ultra and UK food.

<p>
  <img src="docs/screenshots/diary.webp" width="200" alt="Diary: 1,074 kcal left, with the week, protein, carbs and fat, and breakfast below">
  <img src="docs/screenshots/month.webp" width="200" alt="A month at a glance: a ring for every day, red where the day went over its goal">
  <img src="docs/screenshots/meal.webp" width="200" alt="One typed line read as grilled chicken, boiled rice and a 300 kcal dessert, ready to add together">
  <img src="docs/screenshots/search.webp" width="200" alt="A search for apple: one row for all apples with its brands and kinds underneath, then apple pie, juice and crumble">
  <img src="docs/screenshots/portion.webp" width="200" alt="Portion screen: 180 g raw chicken, same as about 135 g grilled">
  <img src="docs/screenshots/cooking.webp" width="200" alt="Salmon cooked in a stainless steel pan with 7 g of olive oil, salt and pepper">
  <img src="docs/screenshots/suggestions.webp" width="200" alt="Oven chips, a tortilla wrap, lettuce and mayonnaise suggested after breaded chicken">
  <img src="docs/screenshots/fits.webp" width="200" alt="What fits: up to 740 kcal for dinner, with two past dinners and four regular foods to add">
  <img src="docs/screenshots/minimal.webp" width="200" alt="The diary with just numbers, one line per food">
  <img src="docs/screenshots/recipe.webp" width="200" alt="A chilli recipe read as mince, tomatoes, onions and beans, 291 kcal a serving">
  <img src="docs/screenshots/photo.webp" width="200" alt="A photo of crisps, chocolate and a sausage roll: named by hand, with the brand and weight read from the packs">
  <img src="docs/screenshots/trends.webp" width="200" alt="Trends in the dark theme: 1,949 kcal a day on average, and a weight trend of 78.2 kg">
</p>

## Install

1. On the phone, open the [latest release](https://github.com/oliverinhalo/CalCounter/releases/latest) and download the `.apk` file.
2. Open it. The first time, Android asks you to allow installs from your browser.
3. For Samsung Health, open CalCounter's **Settings**, then **Samsung Health and Google**, and turn on **Send what I eat**. Then in Samsung Health open Settings, Health Connect, and allow nutrition. **Show my workouts here** and **Share weight and water** work the same way.

The app updates itself: on Wi-Fi it looks for a new release every few hours and installs it after you leave the app. Android asks once whether CalCounter may install apps, when you tap **Update now** for the first time. To be asked every time instead, turn off **Install updates by itself** under Settings, **Updates and about**. Updates keep your diary.

Turn on **Back up every day** under Settings, **Backup**, too, and choose Google Drive: everything is then in one file there, and **I have a backup** on the first screen brings it back on another phone.

## Logging quickly

- **By voice:** "Hey Google, open Cal Add", then "250 gram sirloin steak in a frying pan with a large plate of chips". It's logged with its oil, read back, and shown first if anything isn't clear. It also takes water, weight and exercise, and answers "how much have I got left?". There's a microphone in the diary, the widget and Quick Settings, and Bixby or the side button can start it too: see Settings, **Your diary by voice**.
- **One row for foods that are nearly the same:** tap Apple, or open it to choose a brand or kind. Where they differ, the higher end is counted.
- **One line for a meal:** type or say "2 eggs, toast with butter and an oat flat white" or "a large Big Mac meal", check the list, add it all.
- **One tap** for your usual breakfast, for anything you've had before, and for what goes with the food you just added.
- **Without opening the app:** a reminder when a meal isn't logged, and a home screen widget, both with your usual meal one tap away. The scanner and the microphone can sit in Quick Settings.
- **What fits:** meals and foods that suit the energy and protein you have left, with room kept for later meals.
- **Recipes** from a photo of the page, a shared link or pasted ingredients, worked out per serving.
- **Several barcodes in a row**, for everything on the table at once.
- **Sums in every weight,** such as 1250−380 for a pot without its pan. Your pans are remembered and taken off in one tap. In the search, "500g mince between 4" works too.
- **Move, copy, halve or delete** many foods together: press and hold one in the diary.
- **A photo with a word of help:** say "crisps, chocolate, sausage roll", and the photo adds the brands and sizes that it shows. Without help it tries by itself.
- **Scan** a barcode or label, or **share** a product from a shop's app.
- **Just calories** when that's all you know: type the number where you'd type a food.
- **Where it came from:** tap protein, carbs or fat to see which foods gave you how much, with fibre, sugars, saturates and salt below.
- **Water, weight and exercise** at the end of the day's diary. Workouts from a watch come in by themselves.
- **A month at a glance:** tap the date to see how much of your goal you ate on each day, and tap a day to open it.
- **Different goals on some days**, such as the weekend.
- **A goal that keeps up:** when your weight or your diary call for another one, the app says why and you decide.
- **Just numbers** instead of pictures, with one plain line for each food: diary menu, or Settings.

## How it treats numbers

- Every food says whether its values are for the raw or the cooked weight, and shows the matching weight the other way.
- Lab-measured values, pack labels, typical recipes, conversions and photo estimates are each labelled as what they are.
- Spoons, handfuls and chunks always show their weight in grams. Set your own once and it is used from then on.
- Oil, butter, salt and sauces are added by weight when you say how a food was cooked, and are listed with it.
- Diary entries are snapshots: correcting a food later only changes past days if you say so.
- What your body burns in a day is measured from your own food and weight once there are about three weeks of both, with its margin. Until then it is an estimate from an equation, and says so. The first week of a new diary is left out, because it's mostly water that comes or goes at first.
- Exercise counts only what it takes on top of resting, and only makes room in the goal when you ask for that.

Your diary stays on the phone. What is stored and sent is described in the app under Settings, **Updates and about**, **Privacy and data sources**.

## Build

Needs JDK 21 and the Android SDK.

```sh
./gradlew :domain:test :app:testDebugUnitTest   # tests
./gradlew :app:assembleDebug                    # an APK to try, installed next to the released one
./gradlew :app:recordRoborazziDebug             # screenshots of every screen, in app/build/screens
```

`:domain` holds the nutrition, cooking, measure and parsing logic in plain Kotlin. `:app` holds storage, camera, Health Connect and the interface. See [the plan](docs/PLAN.md) for the reasoning.

## Release

Raise both numbers in `version.properties`, add a section to `CHANGELOG.md` and merge it to `main`. The [workflow](.github/workflows/build.yml) runs the tests, uses the app on an emulator, updates the last release to this one without losing anything, and publishes a signed APK. A merge of exactly the files that its branch already passed with goes straight to publishing. The signing key is explained in [`tools/signing_key.sh`](tools/signing_key.sh).

After a crash the app offers a problem report to share. [`tools/read_report.sh`](tools/read_report.sh) turns one into exact source lines, with the mapping that comes with each release.

## Data

- Contains public sector information from [McCance and Widdowson's Composition of Foods Integrated Dataset 2021](https://www.gov.uk/government/publications/composition-of-foods-integrated-dataset-cofid), licensed under the Open Government Licence v3.0.
- Typical recipes of some takeaway dishes and drinks from the [USDA Food and Nutrient Database for Dietary Studies](https://fdc.nal.usda.gov/download-datasets), which is in the public domain. Other dishes and drinks are worked out in [`tools/staples.txt`](tools/staples.txt) from what is in them or from typical packs.
- Product data from [Open Food Facts](https://world.openfoodfacts.org), under the Open Database Licence.
- Food of restaurant chains from A. O'Hagan (2025), [Dataset to support "Voluntary UK sugar, salt, and calorie reduction targets: Adherence within the highest-grossing restaurants"](https://doi.org/10.5287/ora-6raddkrg9), University of Oxford, licensed under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Sizes of the same item were put together and some names shortened.
