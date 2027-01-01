# Contributing

Bug reports, words the parser gets wrong, new categories and new currencies are all welcome.

1. Open an issue first for anything larger than a small fix.
2. Run `./gradlew :app:testDebugUnitTest` before you send a pull request. Changed how text is read? Add the line to `ParseTest`.
3. A new table or column goes into `data/Schema.kt` as a new version step. Never change an old step: it brings old databases and old backup files up to date. `BackupTest` fails until the new table has rows in it.
4. The app has no internet permission. Please keep it that way.
5. Use invented names, numbers and accounts in tests, examples and screenshots.

Your contribution is licensed under Apache-2.0, like the rest.
