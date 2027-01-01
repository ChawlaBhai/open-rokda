<img src="assets/rokda-logo.svg" alt="Rokda" height="72">

# Open Rokda

A money notebook for Android. Type `chai 20` and it is written down. Everything stays on the phone.

![Four screens: home, the month view, splitting a dinner three ways, and four entries typed in one line](docs/screens.webp)

Most expense apps want an account, or want to read your bank messages. This one is a notebook: you write, it adds up. It can't go online, because it doesn't have the internet permission.

This is the open-source edition of [Rokda](https://getrokda.vercel.app), made to be read, changed and built on.

## What it does

- **Type it like a text.** `chai 40, auto 120 yesterday, rent 15k, salary 95k` becomes four entries with categories and dates. It knows `kal`, `parso`, `2 lakh` and `1,50,000`.
- **One tap for what repeats.** Quick buttons in the app and on a home screen widget.
- **Splits and udhaar.** Divide a bill by heads or by amounts. One net number per person, part payments, and bad debts that stay on record.
- **Month view.** Spending by category, limits, repeating payments, and what is safe to spend today. Only your own share of a split counts. The month can start on your payday.
- **Scan a UPI QR.** The app reads the code, hands it to the payment app you choose, and keeps the entry ready for when you come back. It never pays and never sees a PIN.
- **Vault.** Card and bank details, encrypted with a key held by the phone and opened with a fingerprint or screen lock.
- **Backup.** One JSON file with every table and setting, without the vault's numbers. Restore checks the whole file first, then replaces everything or nothing. There is a CSV export too.
- **Five widgets,** a Quick Settings tile and an optional app lock.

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

## How the code is laid out

Kotlin and Jetpack Compose, one module. Everything is under `app/src/main/java/dev/openrokda`.

| Folder | What is inside |
|---|---|
| `util/` | currency, categories and the parser for typed entries |
| `data/` | tables by version (`Schema.kt`), all reading and writing (`Store.kt`), backup, search, split maths, vault encryption, app lock, NFC card reading |
| `ui/` | the screens |
| `scan/` | the QR scanner and the pay screen |
| `widget/` | home screen widgets |

Amounts are whole numbers of hundredths (paise, cents), so nothing is rounded. `Store.rev` goes up on every write and the screens read again.

## Add a category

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

## Add a currency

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

## Make it yours

- **Name and id:** `applicationId` in `app/build.gradle.kts`, `targetPackage` in `res/xml/shortcuts.xml`, `app_name` in `res/values/strings.xml`. The logo is `logo_wordmark.xml` and `ic_launcher_foreground.xml` in `res/drawable`.
- **Colours and type:** `ui/Theme.kt`.
- **First quick buttons and sample data:** `quickItems()` and `addDemo()` in `data/Store.kt`.
- **Words for income, dates and amounts:** the regular expressions at the top of the parser in `util/Parse.kt`.
- **Release builds** are unsigned. Add your own `signingConfig`.

## What was tested

- The unit tests pass and the debug app builds.
- It was used on an Android 15 emulator with the sample data: adding by keypad and by typing, a three-way split, who owes whom, the month view, and removing the sample data while keeping own entries.
- Scanning a real QR, handing over to a payment app, the vault with a screen lock, and the widgets were not tried there. They need a real phone.

## What it does not do

- No sync, no account, no cloud copy of its own. If Android's backup is on, Android may keep a copy in your Google account.
- No reading of SMS or bank statements, and no payments. It is not connected to any bank, payment network or UPI app.
- Some UPI apps refuse payments started from another app. Then you pay in that app and write the entry by hand.
- No spare key for the vault. Remove the app or the screen lock, and the saved numbers are gone.
- English only, with some Hindi words in the parser.

## Licence

Code under [Apache-2.0](LICENSE). The Rokda name and logo are not included: see [NOTICE](NOTICE). Fonts and libraries are in [THIRD_PARTY.md](THIRD_PARTY.md).
