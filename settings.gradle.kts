pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "tv-limpia"

include(":core:model")
include(":core:spec")
include(":core:ops")
include(":core:probe")
include(":core:planner")
include(":core:limpieza")
include(":adb:wire")
include(":adb:session")
include(":testing:fixtures")
include(":testing:fake-adbd")
include(":tv:app")
