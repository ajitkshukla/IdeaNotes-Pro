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
