import java.util.Properties
import com.android.build.api.variant.FilterConfiguration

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
            // For trying a release on one's own phone. Left unsigned otherwise, as F-Droid signs itself.
            if (providers.gradleProperty("signWithDebugKey").orNull == "true") {
                signingConfig = signingConfigs.getByName("debug")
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
