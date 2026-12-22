pluginManagement {
    repositories {
        gradlePluginPortal {
            content { excludeGroup("org.jetbrains.kotlin") }
        }
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        gradlePluginPortal {
            content { excludeGroup("org.jetbrains.kotlin") }
        }
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
    }
    versionCatalogs { create("libs") { from(files("../../gradle/libs.versions.toml")) } }
}

rootProject.name = "jvm-conventions"
