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
        // Maven Central's alternate official endpoint for the UTP coroutine dependency.
        exclusiveContent {
            forRepository { maven { url = uri("https://repo1.maven.org/maven2/") } }
            filter {
                includeVersion("org.jetbrains.kotlinx", "kotlinx-coroutines-core", "1.6.4")
                includeVersion("org.jetbrains.kotlinx", "kotlinx-coroutines-core-jvm", "1.6.4")
            }
        }
        mavenCentral()
    }
}
rootProject.name = "Aperture"
include(":app")
