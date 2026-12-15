import org.gradle.api.initialization.Settings

/**
 * Extension which is a small layer over the standard [Settings.include] method to standardize the definition of feature
 * modules.
 */
open class SettingsExtension(val settings: Settings) {

    /**
     * Create a module at the relative [path] within the `:foundation` modules.
     */
    fun foundation(
        path: String,
        includeContract: Boolean = true,
        includeImplementation: Boolean = true,
        includeSample: Boolean = false
    ) {
        if (includeContract) settings.include(":foundation:$path-contract")
        if (includeImplementation) settings.include(":foundation:$path")
        if (includeSample) settings.include(":foundation:$path-sample")
    }

    /**
     * Create a module at the relative [path] within the `:features` modules.
     */
    fun feature(
        path: String,
        includeContract: Boolean = false,
        includeImplementation: Boolean = true,
        includeSample: Boolean = false
    ) {
        if (includeContract) settings.include(":features:$path-contract")
        if (includeImplementation) settings.include(":features:$path")
        if (includeSample) settings.include(":features:$path-sample")
    }
}
