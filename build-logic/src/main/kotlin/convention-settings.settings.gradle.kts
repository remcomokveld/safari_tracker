dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google.android")
                includeGroupAndSubgroups("com.google.testing.platform")
            }
        }
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
    }
    versionCatalogs {
        create("androidx") { from("androidx.gradle:gradle-version-catalog:2026.12.00") }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention")
}

extensions.create<SettingsExtension>("modules", settings)

extensions.create<StorageSchemaConvention>("storageSchemas", settings)

registerModuleConventionChecks()
