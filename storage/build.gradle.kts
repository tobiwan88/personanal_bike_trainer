plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    jvmToolchain(21)
    // The code Room generates trips these two extra warnings.
    compilerOptions.freeCompilerArgs.addAll(
        "-Xwarning-level=REDUNDANT_VISIBILITY_MODIFIER:disabled",
        "-Xwarning-level=CAN_BE_VAL:disabled",
    )
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

android {
    namespace = "io.github.tobiwan88.velopace.storage"
    compileSdk = libs.versions.compile.sdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.min.sdk.get().toInt()
    }

    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    api(project(":domain"))
    api(libs.room.runtime)
    implementation(libs.sqlite.framework)
    ksp(libs.room.compiler)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}
