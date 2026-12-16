import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":shared"))
    implementation(project(":sharedUi"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    // Coil needs a network fetcher on the desktop; sharedUi only brings the core.
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
    // `shared` compiles against these but leaves the runtime to each application.
    implementation("com.microsoft.onnxruntime:onnxruntime:1.20.0")
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.26.3")
}

compose.desktop {
    application {
        mainClass = "com.sonorix.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "Sonorix"
            packageVersion = "2.0.0"
            description = "Sonorix for Windows"
            vendor = "Sonorix"
            includeAllModules = true
            // ffmpeg.exe is dropped into appResources/windows by the CI workflow.
            appResourcesRootDir.set(project.layout.projectDirectory.dir("appResources"))
            windows {
                menuGroup = "Sonorix"
                shortcut = true
                dirChooser = true
                perUserInstall = true
                upgradeUuid = "6f1c3b0e-5a52-4d0b-9b1e-3d3c8f6a2e11"
                iconFile.set(project.file("icon.ico"))
            }
        }
    }
}
