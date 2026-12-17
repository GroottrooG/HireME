pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}

rootProject.name = "hireme"

include(
    "common-schemas",
    "crawler",
    "differ",
    "matcher",
    "notifier",
    "api",
    "hiring-index",
)
