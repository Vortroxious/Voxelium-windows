import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

// Voxelium for Windows: the Compose Desktop app. It also runs on macOS for UI work.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

val voxeliumVersion = providers.gradleProperty("voxelium.version").get()

// The build stamp: version, commit and build time, shown in About and as launcher.log's first line,
// so a log can always be matched to the build that wrote it. "+changes" marks uncommitted edits.
val buildStamp = tasks.register("buildStamp") {
    val outDir = layout.buildDirectory.dir("generated/build-stamp")
    val commit = providers.exec {
        commandLine("git", "rev-parse", "--short=8", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.trim().ifEmpty { "unknown" } }
    val dirty = providers.exec {
        commandLine("git", "status", "--porcelain", "--untracked-files=no")
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.isNotBlank() }
    val built = ZonedDateTime.now(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'UTC'"))
    inputs.property("version", voxeliumVersion)
    inputs.property("commit", commit)
    inputs.property("dirty", dirty)
    inputs.property("built", built)
    outputs.dir(outDir)
    doLast {
        val file = outDir.get().file("io/github/voxelium/windows/build-stamp.properties").asFile
        file.parentFile.mkdirs()
        file.writeText(
            "version=$voxeliumVersion\n" +
                "commit=${commit.get()}${if (dirty.get()) "+changes" else ""}\n" +
                "built=$built\n"
        )
    }
}
sourceSets.main { resources.srcDir(buildStamp) }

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
        // JNA (DPAPI, the title bar colours) calls native code; Java 24+ asks for that to be allowed.
        jvmArgs += listOf("-Dfile.encoding=UTF-8", "--enable-native-access=ALL-UNNAMED")

        // No ProGuard: it can't read newer JDKs' classes and strips what JNA and OkHttp reach by reflection.
        buildTypes.release.proguard {
            isEnabled.set(false)
        }
        nativeDistributions {
            // An .exe installer (and, with createDistributable, a folder with Voxelium.exe).
            targetFormats(TargetFormat.Exe)
            packageName = "Voxelium"
            packageVersion = voxeliumVersion
            description = "Voxelium: a Minecraft: Java Edition launcher"
            vendor = "Voxelium contributors"
            licenseFile.set(rootProject.file("LICENSE"))
            modules("java.net.http", "jdk.crypto.ec", "java.management")
            // Mac builds are only for checking the UI; jpackage on macOS refuses a version starting with 0.
            macOS {
                packageVersion = "1.0.0"
            }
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

// A ready-to-run Windows folder (app jars and the .bat launchers), buildable on any OS: the .exe needs Windows.
// scripts/windows-portable.sh adds a Java runtime and zips it. Compose's Skiko jar carries every OS's
// native library (skiko-windows-x64.dll included), so the runtime classpath works on Windows as is.
tasks.register<Sync>("windowsPortableApp") {
    group = "distribution"
    description = "The app jars and launchers for a portable Windows folder (no Java runtime)."
    into(layout.buildDirectory.dir("windows-portable/Voxelium"))
    from(tasks.jar) { into("app") }
    // Jars are named group-file: androidx and JetBrains publish different jars with the same file name.
    val artifacts = configurations.runtimeClasspath.flatMap { it.incoming.artifacts.resolvedArtifacts }
    from(configurations.runtimeClasspath) {
        into("app")
        eachFile {
            val id = artifacts.get().firstOrNull { it.file == file }?.id?.componentIdentifier
            if (id is org.gradle.api.artifacts.component.ModuleComponentIdentifier) name = "${id.group}-$name"
        }
    }
    from(rootProject.file("packaging/windows"))
    from(rootProject.file("LICENSE"))
    preserve { include("runtime/**") }
}
