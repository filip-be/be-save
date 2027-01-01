plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// The workflows pass these from GitHub repository variables, see docs/infra/onboarding.md.
// Without them the app builds, but only the debug build works.
fun setting(name: String) = providers.environmentVariable(name).getOrElse("")

// major.minor comes from version.txt, and the release workflow counts the builds of each.
val majorMinor = providers.fileContents(rootProject.layout.projectDirectory.file("version.txt")).asText.get().trim()
val build = setting("BUILD_NUMBER").ifEmpty { "0" }

/** Android installs an update only if this number grows: 1.2.3 becomes 1_002_0003. */
fun versionCodeOf(version: String): Int {
    val (major, minor, build) = version.split(".").map(String::toInt)
    require(minor < 1_000 && build < 10_000) { "Version $version does not fit into a version code" }
    return major * 10_000_000 + minor * 10_000 + build
}

android {
    namespace = "io.github.filipbe.besave"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    // Both are preinstalled on the runners of GitHub Actions. Elsewhere Gradle downloads them.
    ndkVersion = "30.0.16248370"
    externalNativeBuild.cmake {
        path = file("src/main/cpp/CMakeLists.txt")
        version = "4.1.2"
    }

    defaultConfig {
        applicationId = "io.github.filipbe.besave"
        minSdk = 37
        targetSdk = 37
        versionName = "$majorMinor.$build"
        versionCode = versionCodeOf(versionName!!)

        externalNativeBuild.cmake {
            // Emulators for other processors still get the app, only without the model.
            abiFilters += "arm64-v8a"
            // Optimised also in the debug build, because the model would take minutes to answer without it.
            arguments += "-DCMAKE_BUILD_TYPE=Release"
        }

        buildConfigField("String", "ENTRA_DIRECTORY_ID", "\"${setting("ENTRA_DIRECTORY_ID")}\"")
        buildConfigField("String", "ENTRA_APP_ID", "\"${setting("ENTRA_APP_ID")}\"")
        buildConfigField("String", "SIGNATURE_HASH", "\"${setting("SIGNATURE_HASH")}\"")
        buildConfigField("String", "LEDGER_URL", "\"${setting("LEDGER_URL")}\"")
        manifestPlaceholders["signatureHash"] = setting("SIGNATURE_HASH")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug" // Installs next to the real app, which has another signature.
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coroutines.android)
    implementation(libs.coroutines.play.services)
    implementation(libs.serialization.json)
    implementation(libs.msal) {
        // Only for the dual-screen Surface Duo, and hosted outside Google's and Maven's repositories.
        exclude(group = "com.microsoft.device.display")
    }
    implementation(libs.okhttp)
    implementation(libs.play.services.auth)
    implementation(libs.mlkit.genai.prompt)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    debugImplementation(libs.compose.ui.test.manifest)
}
