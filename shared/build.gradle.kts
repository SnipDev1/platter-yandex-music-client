plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("androidx.room")
}

kotlin {
    applyDefaultHierarchyTemplate()

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    androidTarget {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                api(compose.runtime)
                api(compose.foundation)
                api(compose.material3)
                api("org.jetbrains.compose.material:material-icons-core:1.7.3")
                api(compose.animation)
                api(compose.ui)

                api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
                api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
                api("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:2.8.4")

                api("io.coil-kt.coil3:coil-compose:3.0.4")

                api("androidx.room:room-runtime:2.7.2")
                api("androidx.sqlite:sqlite:2.5.1")
            }
        }

        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
            }
        }

        val jvmCommonMain by creating {
            dependsOn(commonMain)
            dependencies {
                api("com.squareup.okhttp3:okhttp:4.12.0")
                api("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
                api("com.google.zxing:core:3.5.3")
            }
        }

        val jvmCommonTest by creating {
            dependsOn(commonTest)
            dependencies {
                implementation("junit:junit:4.13.2")
                implementation("com.squareup.okhttp3:mockwebserver:4.12.0")
            }
        }

        val androidMain by getting {
            dependsOn(jvmCommonMain)
            dependencies {
                api("androidx.core:core-ktx:1.15.0")
                api("androidx.activity:activity-compose:1.9.3")
                api("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
                api("androidx.palette:palette-ktx:1.0.0")
                api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
                implementation("androidx.camera:camera-core:1.4.1")
                implementation("androidx.camera:camera-camera2:1.4.1")
                implementation("androidx.camera:camera-lifecycle:1.4.1")
                implementation("androidx.camera:camera-view:1.4.1")
                implementation("dev.ffmpegkit-maintained:whisper-android:1.0.0")
            }
        }

        val androidUnitTest by getting {
            dependsOn(jvmCommonTest)
        }

        val desktopMain by getting {
            dependsOn(jvmCommonMain)
            dependencies {
                api(compose.desktop.common)
                api("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
                api("androidx.sqlite:sqlite-bundled:2.5.1")

                // Native audio decoding for FLAC / fMP4 / AAC / MP3 / OGG / WAV
                implementation("org.bytedeco:ffmpeg:7.1-1.5.11")
                implementation("org.bytedeco:javacpp:1.5.11")

                // Embedded Chromium for Yandex ID OAuth
                implementation("me.friwi:jcefmaven:135.0.20")

                // Windows DPAPI + OS integration
                implementation("net.java.dev.jna:jna-platform:5.15.0")

                // Linux MPRIS2 over session D-Bus
                implementation("com.github.hypfvieh:dbus-java-core:5.2.2")
                implementation("com.github.hypfvieh:dbus-java-transport-jnr-unixsocket:5.2.2")

                // Global media keys (Windows & X11)
                implementation("com.github.kwhat:jnativehook:2.2.2")

                // Local audio tag & embedded artwork extraction
                implementation("net.jthink:jaudiotagger:3.0.1")

                // On-device whisper.cpp lyrics recognition
                implementation("io.github.givimad:whisper-jni:1.7.1")
            }
        }

        val desktopTest by getting {
            dependsOn(jvmCommonTest)
            dependencies {
                implementation(compose.desktop.currentOs)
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
}

android {
    namespace = "com.platter.music.shared"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }

    sourceSets {
        getByName("main").resources.srcDir("src/jvmCommonMain/resources")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    add("kspAndroid", "androidx.room:room-compiler:2.7.2")
    add("kspDesktop", "androidx.room:room-compiler:2.7.2")
}
