import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Voxelium for Windows: the Compose Desktop app. It also runs on macOS for UI work.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

val voxeliumVersion = providers.gradleProperty("voxelium.version").get()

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
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.jna)
    implementation(libs.jna.platform)

    testImplementation(libs.junit)
}

compose.desktop {
    application {
        mainClass = "io.github.voxelium.windows.MainKt"
        jvmArgs += listOf("-Dfile.encoding=UTF-8")

        nativeDistributions {
            // An .exe installer (and, with createDistributable, a folder with Voxelium.exe).
            targetFormats(TargetFormat.Exe)
            packageName = "Voxelium"
            packageVersion = voxeliumVersion
            description = "Voxelium: a Minecraft: Java Edition launcher"
            vendor = "Voxelium contributors"
            licenseFile.set(rootProject.file("LICENSE"))
            modules("java.net.http", "jdk.crypto.ec", "java.management")
            windows {
                perUserInstall = true
                menuGroup = "Voxelium"
                shortcut = true
                dirChooser = false
                // Fixed, so a newer installer replaces an older one.
                upgradeUuid = "6f0b6a9e-3c51-4d2c-9a0e-5b8f6f2f1a77"
                iconFile.set(project.file("icons/Voxelium.ico"))
            }
        }
    }
}
