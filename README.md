<p align="center"><img src="assets/rokda-logo.svg" alt="Rokda" height="84"></p>

<p align="center"><b>Open Rokda</b> is a money notebook for Android. Type <code>chai 20</code> and it is written down.</p>

<p align="center">
  <a href="https://github.com/ChawlaBhai/open-rokda/actions/workflows/build.yml"><img src="https://github.com/ChawlaBhai/open-rokda/actions/workflows/build.yml/badge.svg?branch=main" alt="Build status"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-Apache--2.0-4CC764" alt="Licence: Apache 2.0"></a>
  <img src="https://img.shields.io/badge/Android-8%2B-3DDC84?logo=android&logoColor=white" alt="Android 8 or newer">
</p>

![Typing "chai 40, auto 120 yesterday, rent 15k" and getting three entries with their categories and dates, which then show up in the list](docs/media/hero.webp)

Most expense apps want an account, or want to read your bank messages. This one is a notebook: you write, it adds up. It can't go online, because it doesn't have the internet permission. Everything stays on the phone.

<sub>Every picture on this page is the app on an emulator, with sample data and invented people.</sub>

## Type it like a text

`chai 40, auto 120 yesterday, rent 15k, salary 95k` becomes four entries with categories and dates. It knows `kal`, `parso`, `2 lakh` and `1,50,000`. What repeats gets a button of its own.

## Who owes whom

Divide a bill by heads or by amounts. Rokda keeps one net number per person, part payments, and bad debts that stay on record. Udhaar is the Hindi word for money lent.

![A dinner of 900 rupees, split three ways with Arjun and Meera, and the page that now says each of them owes 300](docs/media/split.webp)

## The month

Spending by category, limits, repeating payments, and what is safe to spend today. Only your own share of a split counts. The month can start on your payday.

![A finger moves along the spending line of December and reads off each day, above the biggest categories](docs/media/month.webp)

## On the home screen

Five widgets and a Quick Settings tile. One tap on a quick button writes the entry without opening the app.

![Home screen widgets: what is safe to spend today, and four quick buttons for chai, auto, food and groceries](docs/media/widgets.webp)

## And also

- **Scan a UPI QR.** The app reads the code, hands it to the payment app you choose, and keeps the entry ready for when you come back. It never pays and never sees a UPI PIN.
- **Vault.** Card and bank details, encrypted with a key held by the phone and opened with a fingerprint or screen lock.
- **Backup.** One JSON file with every table and setting, without the vault's numbers. Restore checks the whole file first, then replaces everything or nothing. There is a CSV export too.
- **App lock**, if you want one.

## Try it

The finished app is at [getrokda.vercel.app](https://getrokda.vercel.app). This edition is made to be read, changed and built on, and you build it yourself in the next step.

## Run it

You need JDK 17 and the Android SDK (platform 35). Android Studio brings both. On the command line, set `ANDROID_HOME`, or write `sdk.dir=/path/to/sdk` into `local.properties`.

```bash
git clone https://github.com/ChawlaBhai/open-rokda.git
cd open-rokda
./gradlew :app:testDebugUnitTest   # parser, money, splits, backup, search, CSV
./gradlew :app:assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug        # onto a connected phone or emulator, Android 8 or later
```

On the first screen, **Try sample data** fills the app with made-up entries.

## How it is built

Kotlin and Jetpack Compose, one module. Everything is under `app/src/main/java/dev/openrokda`.

| Folder | What is inside |
|---|---|
| `util/` | currency, categories and the parser for typed entries |
| `data/` | tables by version (`Schema.kt`), all reading and writing (`Store.kt`), backup, search, split maths, vault encryption, app lock, NFC card reading |
| `ui/` | the screens |
| `scan/` | the QR scanner and the pay screen |
| `widget/` | home screen widgets |

Amounts are whole numbers of hundredths (paise, cents), so nothing is rounded. `Store.rev` goes up on every write and the screens read again.

## Make it yours

- **Name and id:** `applicationId` in `app/build.gradle.kts`, `targetPackage` in `res/xml/shortcuts.xml`, `app_name` in `res/values/strings.xml`. The logo is `logo_wordmark.xml` and `ic_launcher_foreground.xml` in `res/drawable`.
- **Colours and type:** `ui/Theme.kt`.
- **First quick buttons and sample data:** `quickItems()` and `addDemo()` in `data/Store.kt`.
- **Words for income, dates and amounts:** the regular expressions at the top of the parser in `util/Parse.kt`.
- **Release builds** are unsigned. Add your own `signingConfig`.

### Add a category

Everything is in [`util/Categories.kt`](app/src/main/java/dev/openrokda/util/Categories.kt).

1. Add a line to `Categories`: name, emoji, colour. It shows up in the entry screen, budgets, insights and the pay screen.

   ```kotlin
   Cat("Pets", "🐕", 0xFFC08A5A),
   ```
2. Add its words to `keywordCats`, so that `dog food 900` finds it. The first line that fits wins, so this one goes above Food, which also knows the word `food`.

   ```kotlin
   Regex("dog|cat|vet|pet") to "Pets",
   ```
3. Should money coming in use it too? Add the name to `IncomeCats`.
4. Add an example to `ParseTest` and run the tests. `MoneyTest` checks that every word list points to a real category.

Names are saved with each entry. If you rename a category, older entries show under Other.

### Add a currency

Everything is in [`util/Currency.kt`](app/src/main/java/dev/openrokda/util/Currency.kt).

1. Use one that is there (`INR`, `USD`, `EUR`) or add yours: code, sign, the words people type for it, and the grouping.

   ```kotlin
   val GBP = Currency("GBP", "£", "gbp|pounds?|quid", Grouping.THOUSANDS)
   ```
2. Point `CURRENCY` at it. Screens, widgets, the parser, search, reminders and the CSV follow.

   ```kotlin
   val CURRENCY = GBP
   ```
3. Run the tests. The examples in `ParseTest`, `SearchTest` and `CsvTest` that are written in rupees need your currency instead.

The app holds one currency at a time and does not convert. It expects two decimals. UPI is rupees only, so for another currency take out Scan: the folder `scan/`, its entries in `AndroidManifest.xml` and `res/xml/shortcuts.xml`, and the buttons that call `nav.scan`.

## What was tested

- The unit tests pass and the debug app builds.
- It was used on an Android 15 emulator with the sample data: adding by keypad and by typing, a three-way split, who owes whom, the month view, the widgets on the home screen, and removing the sample data while keeping own entries.
- Scanning a real QR, handing over to a payment app and the vault with a screen lock were not tried there. They need a real phone.

## What it does not do

- No sync, no account, no cloud copy of its own. If Android's backup is on, Android may keep a copy in your Google account.
- No reading of SMS or bank statements, and no payments. It is not connected to any bank, payment network or UPI app.
- Some UPI apps refuse payments started from another app. Then you pay in that app and write the entry by hand.
- No spare key for the vault. Remove the app or the screen lock, and the saved numbers are gone.
- English only, with some Hindi words in the parser.

## Taking part

[CONTRIBUTING.md](CONTRIBUTING.md) has the few rules, [docs/GOOD-FIRST-ISSUES.md](docs/GOOD-FIRST-ISSUES.md) has small tasks to start with, and [AGENTS.md](AGENTS.md) is the short map of the code for people and coding agents. Report security problems as [SECURITY.md](SECURITY.md) says.

## Licence

Code under [Apache-2.0](LICENSE). The Rokda name and logo are not included: see [NOTICE](NOTICE). Fonts and libraries are in [THIRD_PARTY.md](THIRD_PARTY.md).
