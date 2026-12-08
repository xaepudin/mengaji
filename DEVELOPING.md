# Developing Mengaji

Technical setup, testing, and release notes for building Mengaji from source.

## Build requirements

- Android SDK
- JDK 17 or newer

Build a local debug APK (passing `-PdisableFirebase` when you do not have a
`google-services.json` configured):

```bash
./gradlew assembleMadaniDebug -PdisableFirebase
```

The APK is written to
`app/build/outputs/apk/madani/debug/app-madani-debug.apk`. Install it on a
connected device or emulator with:

```bash
adb install -r app/build/outputs/apk/madani/debug/app-madani-debug.apk
```

## Running tests

Run the unit test suites covering Hifz mode, phonetic search, and collections:

```bash
./gradlew :common:collection:test :feature:ayahbookmark:test \
  :app:testMadaniDebugUnitTest \
  --tests "com.quran.labs.androidquran.view.*" \
  --tests "com.quran.labs.androidquran.ayahsearch.*" \
  --tests "com.quran.labs.androidquran.ui.collection.*" \
  -PdisableFirebase
```

For general repository testing conventions, see
[TESTING_STRATEGY.md](TESTING_STRATEGY.md).

## Release builds

The `Release` GitHub Actions workflow builds a release APK and a Play Store
AAB, either manually (**Actions → Release → Run workflow**) or when a `v*` tag
is pushed. Tagged releases are published on the GitHub releases page.

Configure these repository secrets to sign release artifacts:

| Secret | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64-encoded release keystore (`base64 -i release-key.jks`) |
| `ANDROID_STORE_PASSWORD` | Keystore password |
| `ANDROID_KEY_ALIAS` | Key alias |
| `ANDROID_KEY_PASSWORD` | Key password |

Without those secrets, the workflow still builds unsigned artifacts. The
pipeline passes `-PdisableFirebase` so analytics and crash reporting remain
disabled; register `com.xaepudin.mengaji` in your own Firebase project if you
want them enabled.

## Phonetic search index

Phonetic search uses the trigram index from
[Lafzi](https://github.com/lafzi/lafzi-android) and
[lafzi-indexer](https://github.com/lafzi/lafzi-indexer) (GPL-3.0). The
compressed database lives at `app/src/main/assets/ayah_search/lafzi.sqlite.gz`.
Android's build pipeline expands `.gz` assets into the APK so the app streams
`assets/ayah_search/lafzi.sqlite` into private storage on first launch.

## Open source projects used

- [AndroidX](https://developer.android.com/jetpack/androidx/) & [Jetpack Compose](https://developer.android.com/compose)
- [Kotlin](https://kotlinlang.org) & [Kotlin Coroutines](https://github.com/Kotlin/kotlinx.coroutines)
- [Lafzi](https://github.com/lafzi/lafzi-android)
- [Material Components for Android](https://github.com/material-components/material-components-android)
- [SQLDelight](https://cashapp.github.io/sqldelight/)
- [Metro](https://zacsweers.github.io/metro/)
- [OkHttp](https://square.github.io/okhttp/)
- [Moshi](https://github.com/square/moshi)
- [RxJava 3](https://github.com/ReactiveX/RxJava) & [RxAndroid](https://github.com/ReactiveX/RxAndroid)
- [Timber](https://github.com/JakeWharton/timber)
- [dnsjava](http://dnsjava.org)
- [NumberPicker](https://github.com/ShawnLin013/NumberPicker)
