plugins { id("convention-module") }

android {
    buildFeatures.buildConfig = true
    defaultConfig {
        buildConfigField("String", "COMMUNITY_ENDPOINT", "\"${project.communityEndpoint()}\"")
        buildConfigField(
            "String",
            "COMMUNITY_TESTER_TOKEN",
            "\"${project.communityTesterToken()}\"",
        )
    }
}

registerModuleConventionCheck()
