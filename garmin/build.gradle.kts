plugins {
    alias(libs.plugins.android.library)
}

kotlin {
    jvmToolchain(21)
}

android {
    namespace = "io.github.tobiwan88.velopace.garmin"
    compileSdk = libs.versions.compile.sdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.min.sdk.get().toInt()
    }
}

dependencies {
    api(project(":domain"))
    testImplementation(libs.robolectric)
    testImplementation(libs.kotlin.test)
}
