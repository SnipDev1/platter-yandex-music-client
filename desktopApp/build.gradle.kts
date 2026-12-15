import java.io.File
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

val desktopTarget = providers.gradleProperty("platter.desktopTarget").orElse("current").get()

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)

    when (desktopTarget) {
        "all" -> {
            runtimeOnly("org.bytedeco:ffmpeg:7.1-1.5.11:linux-x86_64")
            runtimeOnly("org.bytedeco:ffmpeg:7.1-1.5.11:windows-x86_64")
            runtimeOnly("org.bytedeco:javacpp:1.5.11:linux-x86_64")
            runtimeOnly("org.bytedeco:javacpp:1.5.11:windows-x86_64")
            runtimeOnly("org.jetbrains.skiko:skiko-awt-runtime-linux-x64:0.8.18")
            runtimeOnly("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:0.8.18")
        }
        "linux" -> {
            runtimeOnly("org.bytedeco:ffmpeg:7.1-1.5.11:linux-x86_64")
            runtimeOnly("org.bytedeco:javacpp:1.5.11:linux-x86_64")
            runtimeOnly("org.jetbrains.skiko:skiko-awt-runtime-linux-x64:0.8.18")
        }
        "windows" -> {
            runtimeOnly("org.bytedeco:ffmpeg:7.1-1.5.11:windows-x86_64")
            runtimeOnly("org.bytedeco:javacpp:1.5.11:windows-x86_64")
            runtimeOnly("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:0.8.18")
        }
        else -> {
            val osName = System.getProperty("os.name").lowercase()
            val archName = System.getProperty("os.arch").lowercase()
            val ffmpegClassifier = when {
                osName.contains("win") -> "windows-x86_64"
                archName.contains("aarch64") || archName.contains("arm64") -> "linux-arm64"
                else -> "linux-x86_64"
            }
            runtimeOnly("org.bytedeco:ffmpeg:7.1-1.5.11:$ffmpegClassifier")
            runtimeOnly("org.bytedeco:javacpp:1.5.11:$ffmpegClassifier")
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.platter.music.desktop.MainKt"

        jvmArgs(
            "--add-opens=java.desktop/sun.awt=ALL-UNNAMED",
            "--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED",
            "--add-opens=java.desktop/java.awt.peer=ALL-UNNAMED",
            "-Xms24m",
            "-Xmx384m",
            "-XX:+UseG1GC",
            "-XX:MaxGCPauseMillis=25",
            "-XX:G1PeriodicGCInterval=30000",
        )

        nativeDistributions {
            targetFormats(
                TargetFormat.Dmg,
                TargetFormat.Msi,
                TargetFormat.Exe,
                TargetFormat.Deb,
                TargetFormat.Rpm,
                TargetFormat.AppImage,
            )
            packageName = "Platter"
            packageVersion = "1.20.15"
            description = "Platter — vinyl turntable client for Yandex Music"
            vendor = "Platter"

            modules(
                "java.instrument",
                "java.logging",
                "java.management",
                "java.naming",
                "java.prefs",
                "java.sql",
                "jdk.crypto.ec",
                "jdk.unsupported",
            )

            linux {
                packageName = "platter"
                shortcut = false
                menuGroup = "AudioVideo;Audio;Player;"
                appCategory = "AudioVideo"
                iconFile.set(project.file("icons/platter.png"))
            }
            windows {
                menuGroup = "Platter"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "b84f1d2e-9a4b-4b02-8d95-86c9f62f7a11"
                iconFile.set(project.file("icons/platter.ico"))
            }
        }
    }
}

val linuxPackagingDir = layout.projectDirectory.dir("packaging/linux")
afterEvaluate {
    val createDistributableTask = tasks.findByName("createDistributable") as? AbstractJPackageTask
        ?: return@afterEvaluate
    val linuxPackagers = listOf("packageRpm" to "rpm", "packageDeb" to "deb")
    linuxPackagers.forEach { (taskName, jpackageType) ->
        val task = tasks.findByName(taskName) as? AbstractJPackageTask ?: return@forEach
        task.dependsOn(createDistributableTask)
        task.inputs.dir(linuxPackagingDir)
        val appImageDir = createDistributableTask.destinationDir.dir("Platter")
        val outputDir = task.destinationDir
        val appName = task.packageName
        val appVer = task.packageVersion
        val appDesc = task.packageDescription
        val appVendor = task.packageVendor
        val linuxPkgName = task.linuxPackageName
        val linuxCat = task.linuxAppCategory
        val jHome = task.javaHome
        val resDir = linuxPackagingDir.asFile
        task.actions.clear()
        task.doLast {
            val dest = outputDir.get().asFile
            dest.listFiles()?.forEach { it.deleteRecursively() }
            dest.mkdirs()
            val cmd = listOf(
                File(jHome.get(), "bin/jpackage").absolutePath,
                "--type", jpackageType,
                "--app-image", appImageDir.get().asFile.absolutePath,
                "--resource-dir", resDir.absolutePath,
                "--name", appName.get(),
                "--app-version", appVer.get(),
                "--description", appDesc.get(),
                "--vendor", appVendor.get(),
                "--linux-package-name", linuxPkgName.get(),
                "--linux-app-category", linuxCat.get(),
                "--dest", dest.absolutePath,
            )
            val exit = ProcessBuilder(cmd).inheritIO().start().waitFor()
            if (exit != 0) {
                error("jpackage ($jpackageType) failed with exit code $exit")
            }
        }
    }
}
