pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    plugins {
        id("com.android.application") version "8.7.3"
        id("com.android.library") version "8.7.3"
        id("org.jetbrains.kotlin.jvm") version "2.0.21"
        id("org.jetbrains.kotlin.android") version "2.0.21"
        id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "EX30Track"

// Saf Kotlin/JVM çekirdek: Android SDK gerektirmez, her yerde derlenir ve test edilir.
include(":core:model", ":core:timing", ":core:sim", ":core:hud")

// Android modülleri. Android SDK olmayan ortamda (ör. yalnız JVM testleri) -Ptrack.jvmOnly=true ile atlanır.
if (providers.gradleProperty("track.jvmOnly").orNull != "true") {
    include(":ui:hud", ":app")
}
