plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    api(project(":domain"))
    api(project(":gpx-sim"))
    testImplementation(libs.coroutines.test)
    testImplementation(libs.kotlin.test)
}
