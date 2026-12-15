dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://api.mapbox.com/downloads/v2/releases/maven")
            authentication {
                create<BasicAuthentication>("basic")
            }
            credentials {
                username = "mapbox"
                password = providers.gradleProperty("MAPBOX_DOWNLOADS_TOKEN").get()
            }
            content {
                includeGroupAndSubgroups("com.mapbox")
            }
        }
    }
    versionCatalogs {
        create("androidx") { from("androidx.gradle:gradle-version-catalog:2026.12.00") }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention")
}

extensions.create<SettingsExtension>("modules", settings)
