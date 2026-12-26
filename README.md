# VeloPace

Android app that rides workouts and GPX routes on a Bluetooth (FTMS) smart trainer. Local-first: no account, no tracking; the online map, its topo view and reading Health Connect are opt-in.

## Build

Needs JDK 21 and the Android SDK.

    ./gradlew test lintDebug :app:assembleDebug
    ./gradlew :app:assembleRelease

The release build writes one unsigned APK per CPU type to `app/build/outputs/apk/release/`. No signing keys belong in this repository.

To try a release build on your own phone, sign it with this machine's Android debug key, which installs over a debug build and keeps its data:

    ./gradlew :app:assembleRelease -PsignWithDebugKey=true

## Release

Raise `versionCode` and `versionName` in `app/build.gradle.kts`, add `changelogs/<versionCode * 10 + 3>.txt` (at most 500 characters) for every language in `fastlane/metadata/android/`, list the release in `ui/.../home/WhatsNewScreen.kt` so the app shows it too, and tag the commit `v<versionName>`.

## Licences

Apache 2.0, see `LICENSE`. Notices of bundled libraries and the font are in `ui/src/main/res/raw/` and shown in the app under Settings, About. Map data © OpenStreetMap contributors (ODbL), served by OpenFreeMap. The topo view shades hills with terrain tiles from [Mapterhorn](https://mapterhorn.com/attribution), which lists the elevation sources and their licences.
