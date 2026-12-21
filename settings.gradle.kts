pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "threatwatch-android"

include(":app")
include(":core:model")
include(":core:domain")
include(":core:network")
include(":core:network-fake")
include(":core:data")
include(":core:designsystem")
include(":core:testing")
include(":feature:feed")
include(":feature:subscriptions")
include(":feature:alerts")
include(":feature:debug")
