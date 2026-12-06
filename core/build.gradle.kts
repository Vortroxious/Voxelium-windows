import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Voxelium's launcher core: copied from Voxelium for Android's VoxeliumCore (plain Kotlin/JVM),
// plus the Windows parts. No UI and no Android dependencies, so its tests run anywhere.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.jna)
    implementation(libs.jna.platform)

    testImplementation(libs.junit)
}

tasks.test {
    // Opt-in tests that use the real network: -Pvoxelium.networkTests=true
    systemProperty("voxelium.networkTests", project.findProperty("voxelium.networkTests") ?: "false")
}
