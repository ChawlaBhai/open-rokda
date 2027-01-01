# Other people's work

## Copied into this repository

| What | Where | Origin | Licence |
|---|---|---|---|
| Plus Jakarta Sans | `app/src/main/res/font/jakarta.ttf` | [tokotype/PlusJakartaSans](https://github.com/tokotype/PlusJakartaSans), unchanged | SIL Open Font License 1.1, text in [licenses/OFL-PlusJakartaSans.txt](licenses/OFL-PlusJakartaSans.txt) |
| Gradle wrapper | `gradlew`, `gradlew.bat`, `gradle/wrapper/` | [gradle/gradle](https://github.com/gradle/gradle) | Apache-2.0 |

The icons and the logo in `res/drawable` and `assets` were drawn for this app.

## Fetched by Gradle when you build

| What | Licence |
|---|---|
| AndroidX (Compose, Activity, Core, Lifecycle, Biometric, Fragment, CameraX), Material icons | Apache-2.0 |
| Kotlin | Apache-2.0 |
| ML Kit barcode scanning (`com.google.mlkit:barcode-scanning`) | Closed source, under the [ML Kit terms](https://developers.google.com/ml-kit/terms). It reads the QR on the phone. |
| JUnit 4 (tests only) | EPL-1.0 |
| org.json (tests only) | Public domain |
| sqlite-jdbc (tests only) | Apache-2.0 |

ML Kit is the one part that is not open source. If you need a build with open parts only, swap it in `scan/ScanActivity.kt`; it is used in `analyze` and `decodeImage`.
