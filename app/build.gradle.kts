import com.android.build.api.variant.FilterConfiguration
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(21)
}

val abiCodes = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2, "x86_64" to 3)

/** Each APK needs its own version code: 10 * versionCode + the ABI's digit. */
androidComponents.onVariants { variant ->
    variant.outputs.forEach { output ->
        val abi = output.filters.single { it.filterType == FilterConfiguration.FilterType.ABI }.identifier
        output.versionCode.set(10 * requireNotNull(android.defaultConfig.versionCode) + abiCodes.getValue(abi))
    }
}

android {
    namespace = "io.github.tobiwan88.velopace"
    compileSdk = libs.versions.compile.sdk.get().toInt()

    defaultConfig {
        applicationId = "io.github.tobiwan88.velopace"
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.compile.sdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
    }

    // The map library's native code is most of the download, so each phone only gets its own.
    splits.abi {
        isEnable = true
        reset()
        include(*abiCodes.keys.toTypedArray())
        isUniversalApk = false
    }

    val releaseStoreFile = providers.environmentVariable("RELEASE_STORE_FILE")
        .orElse(providers.gradleProperty("releaseStoreFile")).orNull
    if (!releaseStoreFile.isNullOrBlank()) {
        signingConfigs {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = providers.environmentVariable("RELEASE_STORE_PASSWORD")
                    .orElse(providers.gradleProperty("releaseStorePassword")).orNull
                keyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS")
                    .orElse(providers.gradleProperty("releaseKeyAlias")).orNull
                keyPassword = providers.environmentVariable("RELEASE_KEY_PASSWORD")
                    .orElse(providers.gradleProperty("releaseKeyPassword")).orNull
            }
        }
    }

    buildFeatures.buildConfig = true
    buildTypes {
        debug {
            val properties = Properties()
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { properties.load(it) }
            val key = properties.getProperty("garmin.apiKey", "").filter { it.code in 33..126 && it.code !in listOf(34, 92) }
            buildConfigField("String", "PERSONAL_KEY", "\"$key\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Left unsigned by default so F-Droid signs itself.
            signingConfig = when {
                !releaseStoreFile.isNullOrBlank() -> signingConfigs.getByName("release")
                providers.gradleProperty("signWithDebugKey").orNull == "true" -> signingConfigs.getByName("debug")
                else -> null
            }
        }
    }

    // A block only Google can read, which F-Droid rejects.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures.compose = true
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    implementation(project(":ble-ftms"))
    implementation(project(":domain"))
    implementation(project(":fit"))
    implementation(project(":garmin"))
    implementation(project(":gpx-sim"))
    implementation(project(":simulator"))
    implementation(project(":storage"))
    implementation(project(":ui"))
    implementation(project(":workout-engine"))
    implementation(libs.activity.compose)
    implementation(libs.health.connect)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.maplibre)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}
