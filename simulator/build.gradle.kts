plugins {
    alias(libs.plugins.android.library)
}

kotlin {
    jvmToolchain(21)
}

android {
    namespace = "io.github.tobiwan88.biketrainer.simulator"
    compileSdk = libs.versions.compile.sdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.min.sdk.get().toInt()
    }
}

dependencies {
    api(project(":ble-ftms"))
    testImplementation(project(":gpx-sim"))
    testImplementation(project(":workout-engine"))
    testImplementation(libs.coroutines.test)
    testImplementation(libs.kotlin.test)
}
