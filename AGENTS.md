# Notes for anyone, person or agent, working on this code

Open Rokda is a money notebook for Android. You type `chai 20` and it is saved on the phone. Kotlin and Jetpack Compose, one module, SQLite, no account, no internet permission. `README.md` is the tour. This page is the short version.

## Commands

JDK 17 and the Android SDK (platform 35) must be there. Set `ANDROID_HOME`, or write `sdk.dir=` into `local.properties`.

```bash
./gradlew :app:testDebugUnitTest    # all unit tests, no phone needed
./gradlew :app:testDebugUnitTest --tests '*ParseTest'    # only how typed text is read
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On the first screen, **Try sample data** fills the app with made-up entries.

## Where things are

Under `app/src/main/java/dev/openrokda/`: `util/` the parser, categories and currency. `data/` tables (`Schema.kt`), every read and write (`Store.kt`), backup, search, splits and the vault. `ui/` the screens. `scan/` the QR scanner. `widget/` the home screen widgets. Tests are in `app/src/test/`.

Two things explain most of the code: amounts are whole paise or cents, and `Store.rev` goes up on every write so that screens read again.

## Rules that must hold

- **No internet permission.** Not for a library, a font or a crash report. It is the promise the app makes.
- **Money is never a decimal number.** Whole hundredths everywhere. Splits must add up to the bill, to the last paisa.
- **Never change an old schema step.** A new table or column is a new version step in `data/Schema.kt`. Old databases and old backup files pass through all of them. `BackupTest` fails until a new table has rows in it.
- **Restore is all or nothing.** A broken file must leave what is on the phone as it was.
- **The vault's numbers stay out** of backups, logs, search and screenshots.
- **A new word or phrase for the parser gets a line in `ParseTest`.** So does every wrong reading you fix.
- **Invented names, amounts and accounts only** in tests, examples and pictures.

## Leave alone

`gradle/wrapper/`, the font in `res/font/`, and the texts in `LICENSE` and `NOTICE`. The Rokda name and logo are not part of the licence. Don't commit signing keys or `local.properties`.

## Before you send it

Run the unit tests and the debug build. Say what you tried it on. Commit messages are one plain sentence about what changed for the person using it.
