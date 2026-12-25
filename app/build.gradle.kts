plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(21)
}

android {
    namespace = "io.github.tobiwan88.biketrainer"
    compileSdk = libs.versions.compile.sdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.tobiwan88.biketrainer"
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.compile.sdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures.compose = true
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(project(":ble-ftms"))
    implementation(project(":fit"))
    implementation(project(":gpx-sim"))
    implementation(project(":simulator"))
    implementation(project(":storage"))
    implementation(project(":ui"))
    implementation(project(":workout-engine"))
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.maplibre)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}
