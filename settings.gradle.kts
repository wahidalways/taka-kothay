pluginManagement {
    repositories {
        google()
        mavenCentral()
    }
}

// Google's and Maven Central only: everything F-Droid's build server can fetch (10 section 5).
dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "taka-kothay"
include(":app", ":core", ":sms")
