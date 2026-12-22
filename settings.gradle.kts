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

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

include(":app")
include(":baselineprofile")
include(":core:model")
include(":core:domain")
include(":core:network")
include(":core:network-fake")
include(":core:data")
include(":core:database")
include(":core:security")
include(":core:designsystem")
include(":core:testing")
include(":core:uitest")
include(":feature:feed")
include(":feature:story")
include(":feature:subscriptions")
include(":feature:alerts")
include(":feature:insights")
include(":feature:debug")
