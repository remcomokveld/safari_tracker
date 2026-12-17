plugins {
    alias(libs.plugins.conventionAppliction)
}

android {
    namespace = "dev.mokveld.safari"
}

dependencies {
    implementation(androidx.work.workRuntime)
    implementation(libs.logcat)
    implementation(androidx.activity.activityCompose)
    implementation(androidx.startup.startupRuntime)
    implementation(androidx.fragment.fragmentKtx)
    implementation(androidx.composeMaterial3.material3)
    implementation(androidx.navigation3.navigation3Ui)
    implementation(androidx.lifecycle.lifecycleViewmodelNavigation3)
    implementation(project(":features:safari"))
    implementation(project(":foundation:common"))
}
