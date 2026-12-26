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

rootProject.name = "velopace"

include(
    ":app",
    ":ble-ftms",
    ":domain",
    ":fit",
    ":garmin",
    ":gpx-sim",
    ":simulator",
    ":storage",
    ":ui",
    ":workout-engine",
)
