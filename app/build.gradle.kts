import org.gradle.api.GradleException
import org.gradle.api.tasks.bundling.Jar
import org.gradle.jvm.toolchain.JavaLanguageVersion

plugins {
    java
    application
    id("org.openjfx.javafxplugin")
    id("org.springframework.boot")
}

javafx {
    version = property("javafxVersion") as String
    modules = listOf("javafx.controls", "javafx.fxml", "javafx.graphics")
}

dependencies {
    implementation(project(":model"))
    implementation(project(":store"))
    implementation(project(":service"))
    implementation(project(":ui"))
    implementation(project(":config"))
    implementation(project(":fintx"))
    implementation("org.eclipse.store:storage-embedded:${property("eclipsestoreVersion")}")
    implementation("org.springframework.boot:spring-boot-starter:${property("springBootVersion")}")
    implementation("ch.qos.logback:logback-classic:${property("logbackVersion")}")
}

application {
    applicationName = "Fintrax"
    mainClass.set("org.fintrax.app.FintraxApplication")
}

val packagingJava = javaToolchains.launcherFor {
    languageVersion.set(JavaLanguageVersion.of(21))
}
val appDistribution = tasks.named("installDist")
val appDistributionDirectory = layout.buildDirectory.dir("install/Fintrax")
val appJar = tasks.named<Jar>("jar")
val windowsUpgradeUuid = "2d80c0a4-5978-4e44-b2ac-b067c5b24ce8"

fun registerJpackageTask(taskName: String, target: String, packageType: String) =
    tasks.register<Exec>(taskName) {
        group = "distribution"
        description = "Packages Fintrax for $target with a bundled Java runtime."
        dependsOn(appDistribution, appJar)

        val outputDirectory = layout.buildDirectory.dir("packages/$target")
        inputs.dir(appDistributionDirectory)
        inputs.property("packageVersion", project.version.toString())
        outputs.dir(outputDirectory)

        workingDir(rootProject.projectDir)
        doFirst {
            val packageVersion = project.version.toString()
            if (!packageVersion.matches(Regex("\\d+\\.\\d+\\.\\d+"))) {
                throw GradleException("Packaging requires a semantic version (MAJOR.MINOR.PATCH), got: $packageVersion")
            }
            val versionParts = packageVersion.split('.')

            val osName = System.getProperty("os.name")
            val expectedOs = when (target) {
                "windows-x64" -> "windows"
                "macos-x64", "macos-arm64" -> "mac"
                "linux-x64" -> "linux"
                else -> throw GradleException("Unsupported packaging target: $target")
            }
            val currentOs = when {
                osName.startsWith("Windows", ignoreCase = true) -> "windows"
                osName.startsWith("Mac", ignoreCase = true) -> "mac"
                osName.startsWith("Linux", ignoreCase = true) -> "linux"
                else -> "unsupported"
            }
            if (currentOs != expectedOs) {
                throw GradleException("$taskName must run on $expectedOs; current OS is $osName")
            }
            val currentArchitecture = when (System.getProperty("os.arch").lowercase()) {
                "x86_64", "amd64" -> "x64"
                "aarch64", "arm64" -> "arm64"
                else -> "unsupported"
            }
            val expectedArchitecture = target.substringAfter('-')
            if (currentArchitecture != expectedArchitecture) {
                throw GradleException(
                    "$taskName must run on $expectedArchitecture; current architecture is $currentArchitecture"
                )
            }

            val jpackageName = if (currentOs == "windows") "jpackage.exe" else "jpackage"
            val jpackage = packagingJava.get().metadata.installationPath.file("bin/$jpackageName").asFile
            val distributionLib = appDistributionDirectory.get().dir("lib").asFile
            val mainJar = appJar.get().archiveFile.get().asFile.name
            val nativePackageVersion = if (currentOs == "mac" && versionParts.first() == "0") {
                listOf("1", versionParts[1], versionParts[2]).joinToString(".")
            } else {
                packageVersion
            }
            val icon = when (currentOs) {
                "windows" -> rootProject.file("packaging/icons/fintrax.ico")
                "mac" -> rootProject.file("packaging/icons/fintrax.icns")
                else -> rootProject.file("ui/src/main/resources/icons/fintrax-256.png")
            }

            project.delete(outputDirectory.get().asFile)
            val arguments = mutableListOf(
                jpackage.absolutePath,
                "--type", packageType,
                "--name", "Fintrax",
                "--app-version", nativePackageVersion,
                "--input", distributionLib.absolutePath,
                "--main-jar", mainJar,
                "--main-class", "org.fintrax.app.FintraxApplication",
                "--add-modules",
                "java.compiler,java.desktop,java.instrument,java.management,java.naming,java.net.http,java.prefs," +
                    "java.scripting,java.smartcardio,java.sql,java.xml,jdk.crypto.ec,jdk.jfr,jdk.localedata," +
                    "jdk.unsupported",
                "--icon", icon.absolutePath,
                "--dest", outputDirectory.get().asFile.absolutePath,
            )
            when (currentOs) {
                "windows" -> arguments.addAll(
                    listOf(
                        "--win-menu",
                        "--win-shortcut",
                        "--win-per-user-install",
                        "--win-upgrade-uuid", windowsUpgradeUuid,
                    )
                )
                "mac" -> arguments.addAll(
                    listOf(
                        "--mac-package-identifier", "org.fintrax.app",
                        "--mac-package-name", "Fintrax",
                        "--mac-app-category", "public.app-category.finance",
                    )
                )
            }
            commandLine(arguments)
        }
    }

registerJpackageTask("packageWindowsInstaller", "windows-x64", "exe")
registerJpackageTask("packageMacX64Dmg", "macos-x64", "dmg")
registerJpackageTask("packageMacArm64Dmg", "macos-arm64", "dmg")
registerJpackageTask("packageLinuxApplicationImage", "linux-x64", "app-image")

tasks.register<Exec>("packageLinuxAppImage") {
    group = "distribution"
    description = "Wraps the Linux application image as a self-contained AppImage."
    dependsOn(tasks.named("packageLinuxApplicationImage"))

    val appImageDirectory = layout.buildDirectory.dir("packages/linux-x64/Fintrax")
    val appImageFile = layout.buildDirectory.file(
        "packages/linux-x64/fintrax-${project.version}-linux-x64.AppImage"
    )
    val builder = rootProject.file("packaging/linux/build-appimage.sh")
    inputs.dir(appImageDirectory)
    inputs.file(builder)
    inputs.file(rootProject.file("ui/src/main/resources/icons/fintrax-256.png"))
    inputs.property("packageVersion", project.version.toString())
    outputs.file(appImageFile)

    doFirst {
        project.delete(appImageFile.get().asFile)
        commandLine(
            "bash",
            builder.absolutePath,
            appImageDirectory.get().asFile.absolutePath,
            project.version.toString(),
            appImageFile.get().asFile.absolutePath,
            rootProject.file("ui/src/main/resources/icons/fintrax-256.png").absolutePath,
        )
    }
}

// macOS selects the Dock icon from JVM launch options before the JavaFX window starts.
if (System.getProperty("os.name").startsWith("Mac", ignoreCase = true)) {
    val dockIcon = rootProject.file("ui/src/main/resources/icons/fintrax-256.png")
    tasks.withType<JavaExec>().configureEach {
        jvmArgs("-Xdock:icon=${dockIcon.absolutePath}")
    }
}
