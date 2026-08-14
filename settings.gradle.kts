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

rootProject.name = "my-tv"
include(":app")
include(":core:model")
include(":core:designsystem")
include(":core:datastore")
include(":core:database")
include(":core:network")
include(":storage:openlist")
include(":library:scraper")
include(":danmaku:dandan")
include(":feature:home")
include(":feature:library")
include(":feature:player")
include(":feature:settings")
