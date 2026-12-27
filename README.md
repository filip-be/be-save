# BeSave

An expense tracking app for Android 17 or later, written in Kotlin with Jetpack Compose.

- What the system does: `docs/<capability>/`
- Why it is built this way: [docs/adr/](docs/adr/)
- How to set up Azure, deploy and release: [docs/infra/](docs/infra/README.md)
- For its users: the [privacy policy](https://filip-be.github.io/be-save/privacy.html) and [terms of service](https://filip-be.github.io/be-save/terms.html), in `docs/`. Change them when BeSave stores something else or contacts another service.

## Build and test

Needs JDK 21 and the Android SDK, which Android Studio installs. If Gradle cannot find the SDK, set `ANDROID_HOME`.

```sh
./gradlew build         # compile, lint and test, as CI does
./gradlew installDebug  # install on a connected phone
```

The debug build skips the sign-in and keeps the "remote" files in a folder on the phone, so it runs without Azure.

## Screenshots in the docs

[DocsScreenshots](app/src/test/kotlin/io/github/filipbe/besave/DocsScreenshots.kt) draws the screenshots in `docs/` with made-up data. It needs no phone, and is skipped unless asked for:

```sh
DOCS_SCREENSHOTS=1 ./gradlew testDebugUnitTest --tests '*DocsScreenshots' --rerun
```

## Versions

Versions are `major.minor.build`, such as `0.1.4`.

- [version.txt](version.txt) holds `major.minor`. Raise the minor version in the pull request that adds a feature. The major version is the developer's decision.
- The release workflow counts the builds from the release tags, starting from 0 for each `major.minor`. Never set the build number or create a tag by hand.
- Never lower the version, because Android refuses to install an older one over a newer one.

## Check scenarios

Verifies that every scenario in `docs/` is referenced by a test. Needs Python 3, no packages. CI runs it on every pull request.

```sh
python3 scripts/check_scenarios.py
```
