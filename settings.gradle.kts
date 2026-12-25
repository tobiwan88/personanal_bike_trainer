pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "bike-trainer"

include(
    ":app",
    ":ble-ftms",
    ":domain",
    ":fit-export",
    ":gpx-sim",
    ":simulator",
    ":storage",
    ":ui",
    ":workout-engine",
)
