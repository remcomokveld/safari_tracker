plugins {
    id("convention-multiplatform")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.power-assert")
}

extensions.add("database", DatabaseConvention(project))

extensions.add("dataStoreSchemas", DataStoreSchemaConvention(project))

extensions.add("storageSchema", StorageSchemaConvention(project))

kotlin {
    android { withHostTest { isIncludeAndroidResources = true } }
}

composeCompiler {
    stabilityConfigurationFiles.add(
        layout.projectDirectory.file(relativePath(rootDir.resolve("stability_config.conf"))),
    )
}

configureJvmTests("androidHostTest", runtimeVersion = 21)

dependencies {
    add("commonMainImplementation", catalogLibrary("compose-runtime"))
    add("commonMainImplementation", catalogLibrary("compose-foundation"))
    add("commonMainImplementation", catalogLibrary("compose-ui"))
    add("commonMainImplementation", catalogLibrary("compose-material3"))
    add("androidMainImplementation", platform(androidXLibrary("compose-composeBom")))
    add("androidMainImplementation", androidXLibrary("composeUi-uiToolingPreview"))
    add("androidMainImplementation", androidXLibrary("composeMaterial-materialIconsExtended"))
    add("androidHostTestImplementation", catalogLibrary("dna-dispatchersTest"))
    add("androidHostTestImplementation", "androidx.work:work-testing:2.12.0")
    add("androidHostTestImplementation", "androidx.room:room-runtime:2.8.4")
    add("androidHostTestImplementation", "org.robolectric:robolectric:4.18.1")
    add("androidHostTestImplementation", "junit:junit:4.13.2")
    add("androidHostTestRuntimeOnly", "org.junit.vintage:junit-vintage-engine")
}
