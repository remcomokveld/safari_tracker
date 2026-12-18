dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
    versionCatalogs {
        create("androidx") { from("androidx.gradle:gradle-version-catalog:2026.12.00") }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention")
}

extensions.create<SettingsExtension>("modules", settings)
