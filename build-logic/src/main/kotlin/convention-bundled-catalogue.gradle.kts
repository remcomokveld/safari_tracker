plugins {
    id("org.jetbrains.kotlin.multiplatform")
}

val catalogue = extensions.create<BundledCatalogueConvention>("bundledCatalogue")
val generateIosCatalogue = tasks.register<GenerateIosCatalogue>("generateIosCatalogue") {
    source.set(catalogue.source)
    packageName.set(catalogue.packageName)
    outputDirectory.set(layout.buildDirectory.dir("generated/catalogue/iosMain"))
}

kotlin.sourceSets.named("iosMain") { kotlin.srcDir(generateIosCatalogue) }
