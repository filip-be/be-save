# BeSave

An expense tracking app for Android 17, written in Kotlin with Jetpack Compose.

- What the system does: `docs/<capability>/`
- Why it is built this way: [docs/adr/](docs/adr/)
- Azure, sign-in and releases: [infra/azure/](infra/azure/)

## Build and test

Needs JDK 21 and the Android SDK, which Android Studio installs. If Gradle cannot find the SDK, set `ANDROID_HOME`.

```sh
./gradlew build         # compile, lint and test, as CI does
./gradlew installDebug  # install on a connected phone
```

The debug build skips the sign-in and keeps the "remote" files in a folder on the phone, so it runs without Azure.

## Check scenarios

Verifies that every scenario in `docs/` is referenced by a test. Needs Python 3, no packages. CI runs it on every pull request.

```sh
python3 scripts/check_scenarios.py
```
