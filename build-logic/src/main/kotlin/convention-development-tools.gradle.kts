plugins { id("convention-module") }

configureKotlinBuildConfiguration()

val buildConfiguration =
    tasks.named<GenerateKotlinBuildConfiguration>("generateKotlinBuildConfiguration")

androidComponents.onVariants { variant ->
    variant.sources.kotlin?.addGeneratedSourceDirectory(buildConfiguration) { it.outputDirectory }
}
