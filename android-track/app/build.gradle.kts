plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val runNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "com.ex30.track.app"
    compileSdk = 35

    defaultConfig {
        // EX30 Reader'dan (com.ex30.batarya / ex30.reader) ayrı paket: ikisi yan yana kurulur.
        applicationId = "com.ex30.track"
        minSdk = 26
        targetSdk = 35
        versionCode = runNumber
        versionName = "0.1.$runNumber"
    }
    // phone: telefon + park hâlinde orta ekran (doğrudan kurulum).
    // car: orta ekran (AAOS) paketi — EX30 Reader'daki gibi Car App Library şablon ekranı ve çizim yüzeyi;
    //      sürüşte açık kalan "EX30 Track Sürüş" ekranı. Yalnızca Play iç test kanalı için (bkz. EX30_COMPATIBILITY.md).
    flavorDimensions += "form"
    productFlavors {
        create("phone") { dimension = "form" }
        create("car") {
            dimension = "form"
            minSdk = 29 // app-automotive bunu ister
        }
    }
    // İmza: anahtar depoda tutulmaz. CI, EX30 Reader ile aynı GitHub Secrets'ı (EX30_KEYSTORE_BASE64 vb.) kullanır.
    signingConfigs {
        create("upload") {
            val ks = file(System.getenv("EX30_KEYSTORE_FILE") ?: "ex30.keystore")
            val pass = System.getenv("EX30_STORE_PASSWORD")
            if (ks.exists() && !pass.isNullOrEmpty()) {
                storeFile = ks
                storePassword = pass
                keyAlias = System.getenv("EX30_KEY_ALIAS") ?: "ex30"
                keyPassword = System.getenv("EX30_KEY_PASSWORD") ?: pass
            }
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            val upload = signingConfigs.getByName("upload")
            if (upload.storeFile != null) signingConfig = upload
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":ui:hud"))
    implementation(project(":core:sim"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    "carImplementation"("androidx.car.app:app:1.4.0")
    "carImplementation"("androidx.car.app:app-automotive:1.4.0")
}
