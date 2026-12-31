import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("rust")
}

val tauriProperties = Properties().apply {
    val propFile = file("tauri.properties")
    if (propFile.exists()) {
        propFile.inputStream().use { load(it) }
    }
}

// codex:awai-app-android-pkg-wamei: the application ID follows the Japanese name.
android {
    compileSdk = 37
    ndkVersion = "27.0.12077973"
    namespace = "network.awai.burauza"
    defaultConfig {
        // Shared Awai system-bars library (checked by awai-os check-system-bars.py).
        manifestPlaceholders["usesCleartextTraffic"] = "false"
        applicationId = "network.awai.burauza"
        minSdk = 24
        targetSdk = 37
        versionCode = tauriProperties.getProperty("tauri.android.versionCode", "1").toInt()
        versionName = tauriProperties.getProperty("tauri.android.versionName", "1.0")
        // AWAI-4683 blocker b: uncompressed JNI libraries so the RC 148
        // packaging step (stage-standard-apps.py) can align them to 16 KiB.
        ndk { abiFilters.addAll(listOf("arm64-v8a", "x86_64")) }
        packaging {
            jniLibs {
                useLegacyPackaging = false
            }
        }
    }
    sourceSets.getByName("main").java.srcDir("../../../../vendor/awai-system-bars/android")
    sourceSets.getByName("main").java.srcDir("../../../../vendor/awai-webview-privacy/android")
    buildTypes {
        getByName("debug") {
            // Debug builds use the shared Android debug signer (~/.android/debug.keystore),
            // the same identity as the sibling apps' development builds. No release signing here.
            manifestPlaceholders["usesCleartextTraffic"] = "false"
            isDebuggable = true
            isJniDebuggable = false
            isMinifyEnabled = false
        }
        getByName("release") {
            optimization {
               enable = true
            }
            proguardFiles(
                *fileTree(".") {
                  include("**/*.pro")
                  exclude("build/**")
                }.files.toTypedArray()
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    buildFeatures {
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
    }
}

rust {
    rootDirRel = "../../../"
}

dependencies {
    implementation("androidx.webkit:webkit:1.14.0")
    // GMS-free WebAuthn bridge (AWAI-4683): core CredentialManager only.
    // credentials-play-services-auth is intentionally NOT included.
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-process:2.10.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test.ext:junit:1.1.4")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.0")
}

apply(from = file("tauri.build.gradle.kts"))
