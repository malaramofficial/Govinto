plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.services)
}

// Release signing uses the admin's OWN upload keystore for this
// applicationId (admin-upload-key.jks at repo root, decoded from
// GitHub secrets by admin.yml) — never the vendor/customer/rider
// keystore. In CI a missing keystore/passwords must FAIL the build:
// silently falling back to debug signing would ship an APK whose
// Google Sign-In is broken (unregistered debug SHA-1). Locally, a
// release build without the keystore still falls back to debug
// signing so developers can compile; that APK is for local testing only.
val releaseKeystoreFile = file("${rootDir}/admin-upload-key.jks")
// Only gate RELEASE tasks: CI runs tests + debug build before the
// keystore is decoded, so failing at configuration time for every
// task would break those steps.
// Scoped to THIS module: another app's release build on the same tree
// (e.g. :rider:assembleRelease) must not trip this module's guard.
val releaseTaskRequested = gradle.startParameter.taskNames.any {
    it.contains("Release") && (it.startsWith(":admin:") || !it.startsWith(":"))
}
val inCi = System.getenv("CI") == "true" && releaseTaskRequested
if (inCi && !releaseKeystoreFile.exists()) {
    throw GradleException(
        "CI release build: admin-upload-key.jks missing — refusing to " +
            "fall back to debug signing. Check ADMIN_RELEASE_KEYSTORE_BASE64 secret."
    )
}
if (inCi && (System.getenv("STORE_PASSWORD").isNullOrBlank() ||
        System.getenv("KEY_PASSWORD").isNullOrBlank())
) {
    throw GradleException(
        "CI release build: STORE_PASSWORD/KEY_PASSWORD env missing — " +
            "refusing to build an unsigned/debug-signed release."
    )
}

android {
    namespace = "com.aistudio.govinto.admin"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aistudio.govinto.admin"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        create("release") {
            if (releaseKeystoreFile.exists()) {
                storeFile = releaseKeystoreFile
                storePassword = System.getenv("STORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "upload"
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            // Minify OFF for now: turn it on (with proguard-rules.pro)
            // only after a minified release APK is device-tested.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (releaseKeystoreFile.exists()) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    // Google Sign-In (same as the vendor/rider apps): Credential
    // Manager + Google ID token -> Firebase credential.
    implementation(libs.play.services.auth)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    // Same lintVitalRelease guard as the rider module: pin a modern
    // Fragment so the ActivityResult API check passes on release builds.
    implementation("androidx.fragment:fragment-ktx:1.8.2")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
