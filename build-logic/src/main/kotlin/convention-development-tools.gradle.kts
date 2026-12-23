plugins { id("convention-module") }

android { buildFeatures.buildConfig = false }

val buildConfiguration =
    generateKotlinBuildConfiguration(
        "dev.mokveld.safari.developertools",
        mapOf(
            "communityEndpoint" to project.communityEndpoint(),
            "communityTesterToken" to project.communityTesterToken(),
        ),
    )

androidComponents.onVariants { variant ->
    variant.sources.kotlin?.addGeneratedSourceDirectory(buildConfiguration) { it.outputDirectory }
}
