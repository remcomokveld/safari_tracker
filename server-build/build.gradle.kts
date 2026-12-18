// Standalone JVM entry point for containers: reuse the same modules and version catalogue.
plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
