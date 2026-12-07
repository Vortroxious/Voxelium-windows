import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.security.MessageDigest
import java.util.zip.ZipFile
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
// The installer's version needs three parts (MAJOR.MINOR.BUILD): "1.0" → "1.0.0".
val installerVersion = (voxeliumVersion.split(".") + listOf("0", "0")).take(3).joinToString(".")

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

// The built-in CurseForge API key (as in Voxelium for iOS): from CURSEFORGE_API_KEY (a GitHub
// Actions secret) or the git-ignored Config/curseforge.key, into the resource /curseforge-key.txt.
// Never in git, never printed; only a hash of it is kept as the task's input. Without one, the
// app asks players for their own key.
val curseForgeKey = tasks.register("curseForgeKey") {
    val outDir = layout.buildDirectory.dir("generated/curseforge-key")
    val key = providers.environmentVariable("CURSEFORGE_API_KEY")
        .orElse(providers.fileContents(rootProject.layout.projectDirectory.file("Config/curseforge.key")).asText)
        .map { it.filterNot(Char::isWhitespace) }
        .orElse("")
    val keyHash = key.map { k ->
        if (k.isEmpty()) "none" else MessageDigest.getInstance("SHA-256").digest(k.toByteArray()).joinToString("") { "%02x".format(it) }
    }
    inputs.property("keyHash", keyHash)
    outputs.dir(outDir)
    doLast {
        val dir = outDir.get().asFile
        dir.deleteRecursively()
        dir.mkdirs()
        val k = key.get()
        if (k.isNotEmpty()) File(dir, "curseforge-key.txt").writeText(k)
        logger.lifecycle("CurseForge key: " + if (k.isNotEmpty()) "built in" else "none (players enter their own)")
    }
}
sourceSets.main { resources.srcDir(curseForgeKey) }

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
            packageVersion = installerVersion
            description = "Voxelium: a Minecraft: Java Edition launcher"
            vendor = "Voxelium contributors"
            licenseFile.set(rootProject.file("LICENSE"))
            // The Java modules the bundled runtime keeps (from :app:suggestRuntimeModules, plus TLS's EC
            // ciphers): java.prefs holds the interface choices, java.net.http the sign-in window.
            modules("java.instrument", "java.management", "java.net.http", "java.prefs", "jdk.crypto.ec", "jdk.management", "jdk.unsupported")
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

// THIRD_PARTY_NOTICES.txt for About → Third-party licences and the release: every library in the
// app with its licence from its Maven POM (or a parent POM), the licence and NOTICE files inside its
// jar, then the full texts of the licences used (packaging/licenses).
val thirdPartyNotices = tasks.register("thirdPartyNotices") {
    val outDir = layout.buildDirectory.dir("generated/notices")
    val runtime = configurations.runtimeClasspath
    val licenseDir = rootProject.file("packaging/licenses")
    inputs.files(runtime)
    inputs.dir(licenseDir)
    outputs.dir(outDir)
    doLast {
        val modules = runtime.get().incoming.resolutionResult.allComponents
            .mapNotNull { it.id as? org.gradle.api.artifacts.component.ModuleComponentIdentifier }
            .sortedBy { "${it.group}:${it.module}" }
        fun pom(group: String, module: String, version: String): groovy.util.Node? {
            val result = dependencies.createArtifactResolutionQuery()
                .forModule(group, module, version)
                .withArtifacts(org.gradle.maven.MavenModule::class.java, org.gradle.maven.MavenPomArtifact::class.java)
                .execute()
            val file = result.resolvedComponents.flatMap { it.getArtifacts(org.gradle.maven.MavenPomArtifact::class.java) }
                .filterIsInstance<org.gradle.api.artifacts.result.ResolvedArtifactResult>().firstOrNull()?.file ?: return null
            return groovy.xml.XmlParser(false, false).parse(file)
        }
        fun child(n: groovy.util.Node, name: String): groovy.util.Node? =
            n.children().filterIsInstance<groovy.util.Node>().firstOrNull { (it.name() as? String ?: it.name().toString()).substringAfter("}") == name }
        fun licenses(group: String, module: String, version: String, depth: Int = 0): List<Pair<String, String>> {
            val p = pom(group, module, version) ?: return emptyList()
            val list = child(p, "licenses")?.children()?.filterIsInstance<groovy.util.Node>()?.map {
                (child(it, "name")?.text()?.trim() ?: "?") to (child(it, "url")?.text()?.trim() ?: "")
            }.orEmpty()
            if (list.isNotEmpty() || depth > 4) return list
            val parent = child(p, "parent") ?: return list
            return licenses(child(parent, "groupId")!!.text(), child(parent, "artifactId")!!.text(), child(parent, "version")!!.text(), depth + 1)
        }
        val jars = runtime.get().incoming.artifacts.resolvedArtifacts.get()
            .associateBy({ (it.id.componentIdentifier as? org.gradle.api.artifacts.component.ModuleComponentIdentifier)?.let { m -> "${m.group}:${m.module}" } }, { it.file })
        val text = StringBuilder()
        text.append("Voxelium for Windows: third-party notices\n\n")
        text.append("Voxelium is free software under the GNU General Public License v3.0 (LICENSE).\n")
        text.append("It is built with the libraries below, each under its own licence. The installer also\n")
        text.append("bundles a Java runtime (Eclipse Temurin, GPLv2 with the Classpath Exception); its notices\n")
        text.append("are in the runtime's legal folder.\n\n")
        text.append("Interface font: Inter, SIL Open Font License 1.1 (full text below).\n")
        text.append("JNA is offered under LGPL-2.1-or-later or Apache-2.0; Voxelium uses it under Apache-2.0.\n\n")
        text.append("== Libraries ==\n\n")
        val inJars = StringBuilder()
        for (m in modules) {
            val lic = licenses(m.group, m.module, m.version)
            text.append("${m.group}:${m.module}:${m.version}\n")
            if (lic.isEmpty()) text.append("    licence: see the files from its jar below\n")
            lic.forEach { (name, url) -> text.append("    licence: $name${if (url.isNotEmpty()) " ($url)" else ""}\n") }
            val jar = jars["${m.group}:${m.module}"] ?: continue
            if (!jar.name.endsWith(".jar")) continue
            ZipFile(jar).use { zip ->
                zip.entries().asSequence()
                    .filter { !it.isDirectory && Regex("(?i)^META-INF/.*(LICEN[SC]E|NOTICE|COPYING)[^/]*$").matches(it.name) && it.size in 1..200_000 }
                    .sortedBy { it.name }
                    .forEach { e ->
                        inJars.append("---- ${m.group}:${m.module}:${m.version}: ${e.name} ----\n")
                        inJars.append(zip.getInputStream(e).readBytes().toString(Charsets.UTF_8).trimEnd()).append("\n\n")
                    }
            }
        }
        text.append("\n== Licence and notice files from the libraries' jars ==\n\n").append(inJars)
        licenseDir.listFiles { f -> f.isFile && f.name.endsWith(".txt") }?.sortedBy { it.name }?.forEach { f ->
            text.append("\n== ${f.name.removeSuffix(".txt")} ==\n\n").append(f.readText().trimEnd()).append("\n")
        }
        val out = outDir.get().asFile
        out.mkdirs()
        File(out, "THIRD_PARTY_NOTICES.txt").writeText(text.toString())
    }
}
sourceSets.main { resources.srcDir(thirdPartyNotices) }
