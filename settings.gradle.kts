pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    // Versions for the desktop module's plugins, same as the root build file's.
    plugins {
        id("org.jetbrains.kotlin.jvm") version "2.3.20"
        id("org.jetbrains.kotlin.plugin.compose") version "2.3.20"
        id("org.jetbrains.compose") version "1.10.3"
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // NewPipeExtractor is published via JitPack.
        maven("https://jitpack.io")
    }
}

rootProject.name = "Sonorix"
include(":shared")
include(":sharedUi")
// Windows / desktop app (Compose Desktop). Always included: it needs no Android SDK.
include(":desktop")

// The Android module only when there is an SDK to build it against. A machine
// set up for the desktop alone has none, and including it there fails at
// configuration time — before the desktop module it has nothing to do with can
// build at all.
// Read as a Properties file, not line by line: Android Studio writes the path
// escaped (`C\:\Users\...` on Windows), and only Properties undoes that.
val androidSdk: String? = file("local.properties")
    .takeIf { it.isFile }
    ?.let { f -> java.util.Properties().apply { f.inputStream().use(::load) } }
    ?.getProperty("sdk.dir")
    ?.trim()
    ?: System.getenv("ANDROID_HOME")
    ?: System.getenv("ANDROID_SDK_ROOT")

if (androidSdk != null && file(androidSdk).isDirectory) {
    include(":app")
    // Temporarily out of the build so the phone app compiles on its own.
    // To bring them back, uncomment these two lines (nothing else to change):
    //   :tv      — the Android TV app (no module depends on it)
    //   :wearos  — the Wear OS watch app. With it back, the phone build also bundles the watch
    //              APK again (see BundleWearApk in app/build.gradle.kts, which switches itself
    //              on when :wearos exists). The phone app compiles against ../wearos/protocol
    //              either way, so keep that folder in place.
    // include(":tv")
    // include(":wearos")
} else {
    logger.lifecycle("No Android SDK found — building the desktop targets only.")
}
