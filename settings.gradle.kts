// GitHub-hosted runners are often rate-limited by repo.maven.apache.org (HTTP 429).
// The Google mirror serves the same Maven Central content.
pluginManagement {
    repositories {
        google()
        maven {
            name = "GoogleMavenCentral"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2")
        }
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven {
            name = "GoogleMavenCentral"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2")
        }
        mavenCentral()
    }
}

rootProject.name = "LibrezamDroid"
include(":app", ":core")
