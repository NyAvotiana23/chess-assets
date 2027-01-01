import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

application {
    mainClass.set("io.github.nyavotiana23.chessassets.tools.openingbuilder.MainKt")
    // Every replayed game is held in memory until the tree is pruned.
    applicationDefaultJvmArgs = listOf("-Xmx4g")
}

dependencies {
    implementation(project(":core:chess"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.chesslib)
    implementation(libs.sqlite.jdbc)
    testImplementation(libs.bundles.jvm.test)
    testRuntimeOnly(libs.bundles.jvm.test.runtime)
}

// Relative paths given to `run` are relative to the repository root.
tasks.named<JavaExec>("run") { workingDir = rootDir }

tasks.test { useJUnitPlatform() }
