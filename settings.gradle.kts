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
        // Limit the mirror to the large test runtime affected by Central rate limits.
        maven("https://maven-central.storage-download.googleapis.com/maven2") {
            content { includeModule("org.robolectric", "nativeruntime-dist-compat") }
        }
        mavenCentral()
    }
}

rootProject.name = "IdeaNotesPro"
include(
    ":core:model",
    ":core:designsystem",
    ":feature:ink",
    ":feature:canvas-objects",
    ":feature:ai",
    ":feature:extensions",
    ":app"
)
