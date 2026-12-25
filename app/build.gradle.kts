plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The workflows pass these from GitHub repository variables, see infra/azure/README.md.
// Without them the app builds, but only the debug build works.
fun setting(name: String) = providers.environmentVariable(name).getOrElse("")

android {
    namespace = "io.github.filipbe.besave"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.filipbe.besave"
        minSdk = 37
        targetSdk = 37
        versionName = setting("BUILD_NUMBER").ifEmpty { "1" }
        versionCode = versionName!!.toInt()

        buildConfigField("String", "ENTRA_DIRECTORY_ID", "\"${setting("ENTRA_DIRECTORY_ID")}\"")
        buildConfigField("String", "ENTRA_APP_ID", "\"${setting("ENTRA_APP_ID")}\"")
        buildConfigField("String", "SIGNATURE_HASH", "\"${setting("SIGNATURE_HASH")}\"")
        buildConfigField("String", "LEDGER_URL", "\"${setting("LEDGER_URL")}\"")
        manifestPlaceholders["signatureHash"] = setting("SIGNATURE_HASH")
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
    implementation(libs.msal) {
        // Only for the dual-screen Surface Duo, and hosted outside Google's and Maven's repositories.
        exclude(group = "com.microsoft.device.display")
    }
    implementation(libs.okhttp)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    debugImplementation(libs.compose.ui.test.manifest)
}
