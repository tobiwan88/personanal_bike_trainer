plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

/** Copies the store's changelogs into raw resources, so that the app tells the same about a release. */
abstract class ReleaseNotes : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val metadata: DirectoryProperty

    @get:OutputDirectory
    abstract val resources: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun copy() {
        files.sync {
            into(resources)
            mapOf("en-US" to "raw", "de-DE" to "raw-de").forEach { (language, folder) ->
                from(metadata.dir("$language/changelogs")) {
                    into(folder)
                    rename { "release_$it" }
                }
            }
        }
    }
}

androidComponents.onVariants { variant ->
    val releaseNotes = tasks.register<ReleaseNotes>("${variant.name}ReleaseNotes") {
        metadata = rootProject.layout.projectDirectory.dir("fastlane/metadata/android")
    }
    variant.sources.res?.addGeneratedSourceDirectory(releaseNotes, ReleaseNotes::resources)
}

kotlin {
    jvmToolchain(21)
}

android {
    namespace = "io.github.tobiwan88.velopace.ui"
    compileSdk = libs.versions.compile.sdk.get().toInt()

    defaultConfig {
        minSdk = libs.versions.min.sdk.get().toInt()
    }

    buildFeatures.compose = true
    testOptions.unitTests.isIncludeAndroidResources = true
}

// The screenshot tests write here. Declared, so that a test run taken from the cache brings the pictures too.
tasks.withType<Test>().configureEach {
    outputs.dir(layout.buildDirectory.dir("screenshots"))
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceAtLeast(1)
}

dependencies {
    api(project(":gpx-sim"))
    api(project(":workout-engine"))
    api(platform(libs.compose.bom))
    api(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.compose.tooling.preview)
    constraints {
        // Align transitive lifecycle artifacts with :app so Android Lint runs its lifecycle checks.
        implementation(libs.lifecycle.runtime.compose)
    }
    debugImplementation(libs.compose.tooling)
    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.robolectric)
}

if (providers.gradleProperty("quick").isPresent) {
    tasks.withType<Test>().configureEach {
        systemProperty("velopace.skipPictures", "true")
        listOf("History", "Home", "Settings", "TrainingPlan", "Workout").forEach {
            filter.excludeTestsMatching("*${it}ScreenshotTest")
        }
    }
}
