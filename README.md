# VeloPace

Android app that rides workouts and GPX routes on a Bluetooth smart trainer. Local-first: no account, no tracking; the online map, its topo view, Health Connect hints and Garmin Connect imports are opt-in.

<img src="docs/demo.gif" width="360" alt="VeloPace demo with made-up data: home with today's suggestion, workout list, workout ride with interval countdown, route ride with map line, free ride, training plan, progress and settings">

## Trainers

Only the Elite Direto XR has been tried. The others should work, but nobody has ridden them with this app yet.

- Smart trainers with Bluetooth FTMS (Fitness Machine Service). Without simulation mode, workouts work but climbs are not felt; without target power, the other way round. The app says which.
- Tacx trainers that speak FE-C over Bluetooth instead, such as NEO, NEO 2, NEO 2T and older Tacx smart trainers. ANT+ radio is not used.
- Trainers and rollers that only have a Bluetooth Cycling Power sensor, shown without resistance control. Power meters on the bike appear in the same list.

## Build

Needs JDK 21 and the Android SDK.

    ./gradlew test lintDebug :app:assembleDebug
    ./gradlew :app:assembleRelease

The release build writes one unsigned APK per CPU type to `app/build/outputs/apk/release/`. No signing keys belong in this repository.

To try a release build on your own phone, sign it with this machine's Android debug key, which installs over a debug build and keeps its data:

    ./gradlew :app:assembleRelease -PsignWithDebugKey=true

## Release

Raise `versionCode` and `versionName` in `app/build.gradle.kts`, add `changelogs/<versionCode * 10 + 3>.txt` (at most 500 characters) for every language in `fastlane/metadata/android/`, list the release in `ui/.../home/WhatsNewScreen.kt` so the app shows it too, and tag the commit `v<versionName>`.

To sign a release build locally, provide `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD` as environment variables or Gradle properties (`releaseStoreFile`, etc.). Tagging `v<versionName>` runs `.github/workflows/release.yml` to verify, build per-ABI APKs with `SHA256SUMS.txt` (signed if `RELEASE_KEYSTORE_BASE64` and the matching secrets are set), and publish a GitHub Release.

## Licences

Apache 2.0, see `LICENSE`. Notices of bundled libraries and the font are in `ui/src/main/res/raw/` and shown in the app under Settings, About. Map data © OpenStreetMap contributors (ODbL), served by OpenFreeMap. The topo view shades hills with terrain tiles from [Mapterhorn](https://mapterhorn.com/attribution), which lists the elevation sources and their licences.

Under Settings → Garmin Connect, activate your own [Personal API key](https://developer.garmin.com/gc-developer-program/personal/personal-faq/) for personal use only. Import looks at the 50 newest cycling activities, downloads those not yet in the history, and reads sleep and resting heart rate on demand. Never share your key or a debug APK built with `garmin.apiKey` in local.properties. Release builds omit the prefill.
