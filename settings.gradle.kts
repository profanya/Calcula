pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "ExpressiveCalculator"
include(":app")
include(":core:model")
include(":core:prefs")
include(":core:updater")
include(":core:native")
include(":feature:car")