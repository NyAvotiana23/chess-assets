import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension
import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.kover) apply false
}

val MIN_CORE_COVERAGE = 90

val ktlintVersion = libs.versions.ktlint.engine.get()

subprojects {
    // ":core" and ":tools" are empty containers.
    if (!buildFile.exists()) return@subprojects

    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    apply(plugin = "io.gitlab.arturbosch.detekt")

    configure<KtlintExtension> {
        version.set(ktlintVersion)
        filter { exclude { it.file.path.contains("${File.separator}build${File.separator}") } }
    }
    configure<DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        source.setFrom("src/main/kotlin", "src/test/kotlin", "src/androidTest/kotlin")
    }

    // ARCHITECTURE §10: the core modules keep at least 90 % line coverage. ":core:model" only declares types.
    if (path.startsWith(":core:") && path != ":core:model") {
        apply(plugin = "org.jetbrains.kotlinx.kover")
        configure<KoverProjectExtension> {
            reports { verify { rule { minBound(MIN_CORE_COVERAGE) } } }
        }
    }
}
