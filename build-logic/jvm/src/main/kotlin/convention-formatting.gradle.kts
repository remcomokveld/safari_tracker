import com.ncorti.ktfmt.gradle.tasks.KtfmtCheckTask
import com.ncorti.ktfmt.gradle.tasks.KtfmtFormatTask

plugins { id("com.ncorti.ktfmt.gradle") }

ktfmt { kotlinLangStyle() }

// Root scripts are covered by the plugin's script tasks. Include the rest of the
// repository here, including included builds, without configuring other projects.
val kotlinFiles =
    fileTree(layout.projectDirectory) {
        include("**/*.kt", "**/*.kts")
        exclude(
            "*.kts",
            "**/build/**",
            "**/.gradle/**",
            "**/.kotlin/**",
            "**/.git/**",
            "**/.codegraph/**",
            "**/.codex/**",
            "**/.codex-attachments/**",
        )
    }

val checkProject =
    tasks.register<KtfmtCheckTask>("ktfmtCheckProject") {
        description = "Checks Kotlin sources and scripts throughout the repository."
        source = kotlinFiles
    }
val formatProject =
    tasks.register<KtfmtFormatTask>("ktfmtFormatProject") {
        description = "Formats Kotlin sources and scripts throughout the repository."
        source = kotlinFiles
    }

tasks.named("ktfmtCheck") { dependsOn(checkProject) }

tasks.named("ktfmtFormat") { dependsOn(formatProject) }

tasks.matching { it.name == "check" }.configureEach { dependsOn("ktfmtCheck") }

registerModuleConventionCheck()
