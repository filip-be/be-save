# BeSave

An expense tracking app for Android 17 or later, written in Kotlin with Jetpack Compose.

- What the system does: `docs/<capability>/`
- Why it is built this way: [docs/adr/](docs/adr/)
- How to set up Azure, deploy and release: [docs/infra/](docs/infra/README.md)
- For its users: the [privacy policy](https://filip-be.github.io/be-save/privacy.html) and [terms of service](https://filip-be.github.io/be-save/terms.html), in `docs/`

## Build and test

Needs JDK 21 and the Android SDK, which Android Studio installs. If Gradle cannot find the SDK, set `ANDROID_HOME`. The first build also downloads the NDK, CMake and [llama.cpp](https://github.com/ggml-org/llama.cpp), and compiles it for a few minutes.

```sh
./gradlew build         # compile, lint and test, as CI does
./gradlew installDebug  # install on a connected phone
```

The debug build skips the sign-in and keeps the "remote" files in a folder on the phone, so it runs without Azure.

### Try a pull request on a phone

CI builds the debug app for every pull request. Sign in to GitHub on the phone, open the CI run and its Summary, and install `app-debug.apk` from Artifacts.

- It is called "BeSave debug", installs next to the real app and keeps a Ledger of its own on the phone. Use it to try the screens, not for real data.
- Each CI run signs with a new key, so uninstall the previous debug app first. That deletes its Ledger.
- It cannot be connected to Gmail, because Google knows only the released app.
- If Android asks which app opens after a bank's login, choose the one where you started.

## Try the decision model on a PC

[LlamaModelTest](app/src/test/kotlin/io/github/filipbe/besave/banks/suggesting/LlamaModelTest.kt) asks the real model made-up questions, compares its answers with those of llama-cpp-python, and checks that it suggests what the scenarios say. It needs CMake, Ninja, a C++ compiler and [basal-2.0-mini-Q5_K_M.gguf](https://huggingface.co/Remek/basal-2.0-mini-GGUF) (1.2 GB), and is skipped unless asked for. Run it after a change to the prompt, to the questions in `banks/suggesting`, to `app/src/main/cpp` or to the version of llama.cpp:

```sh
cmake -G Ninja -S app/src/main/cpp -B build/llama -DCMAKE_BUILD_TYPE=Release && cmake --build build/llama
DECISION_MODEL=/path/to/basal-2.0-mini-Q5_K_M.gguf ./gradlew testDebugUnitTest --tests '*LlamaModelTest' --rerun
```

## Screenshots in the docs

[DocsScreenshots](app/src/test/kotlin/io/github/filipbe/besave/DocsScreenshots.kt) draws the screenshots in `docs/` with made-up data. It needs no phone, and is skipped unless asked for:

```sh
DOCS_SCREENSHOTS=1 ./gradlew testDebugUnitTest --tests '*DocsScreenshots' --rerun
```

## Versions

Versions are `major.minor.build`, such as `0.1.4`.

- [version.txt](version.txt) holds `major.minor`. Raise the minor version in the pull request that adds a feature. The major version is the developer's decision.
- The release workflow counts the builds from the release tags, starting from 0 for each `major.minor`. Never set the build number or create a tag by hand.
- The release with the [model for Suggestions](docs/infra/onboarding.md#13-publish-the-model) is not a version of the app and has a tag of its own.
- Never lower the version, because Android refuses to install an older one over a newer one.

## Check scenarios

Verifies that every scenario in `docs/` is referenced by a test. Needs Python 3, no packages. CI runs it on every pull request.

```sh
python3 scripts/check_scenarios.py
```
