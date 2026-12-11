plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.devtools.ksp)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aistudio.govinto.ufwzqd"
        minSdk = 24
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Cloudinary values come from gradle.properties / local.properties / env,
        // never from hardcoded source. The defaults below keep existing builds
        // working; restrict the unsigned upload preset in the Cloudinary
        // dashboard (see README) because anyone with the preset can upload.
        val cloudinaryCloudName: String = (project.findProperty("CLOUDINARY_CLOUD_NAME") as String?)
            ?: System.getenv("CLOUDINARY_CLOUD_NAME") ?: "dsnetrfzy"
        val cloudinaryUploadPreset: String = (project.findProperty("CLOUDINARY_UPLOAD_PRESET") as String?)
            ?: System.getenv("CLOUDINARY_UPLOAD_PRESET") ?: "govinto_upload"
        buildConfigField("String", "CLOUDINARY_CLOUD_NAME", "\"$cloudinaryCloudName\"")
        buildConfigField("String", "CLOUDINARY_UPLOAD_PRESET", "\"$cloudinaryUploadPreset\"")
    }
    // Release signing (round-3, R3-11): in CI a release build MUST fail loudly
    // when the keystore/passwords are missing — silently debug-signing a
    // "release" APK ships something Play rejects and users cannot update over.
    // Locally (no CI env) the debug fallback keeps `./gradlew assembleRelease`
    // working on a fresh checkout.
    val releaseKeystoreFile = file("${rootDir}/my-upload-key.jks")
    val isCi = System.getenv("CI") == "true" || System.getenv("GITHUB_ACTIONS") == "true"
    val releaseSigningReady = releaseKeystoreFile.exists() &&
        !System.getenv("STORE_PASSWORD").isNullOrBlank() &&
        !System.getenv("KEY_PASSWORD").isNullOrBlank()
    if (isCi && !releaseSigningReady) {
        gradle.taskGraph.whenReady {
            val wantsRelease = allTasks.any { it.name.contains("release", ignoreCase = true) }
            if (wantsRelease) {
                throw GradleException(
                    "Release signing is not configured in CI: my-upload-key.jks and " +
                        "STORE_PASSWORD/KEY_PASSWORD env must be present. Refusing to " +
                        "produce a debug-signed release build."
                )
            }
        }
    }
    signingConfigs {
        create("release") {
            if (releaseSigningReady) {
                storeFile = releaseKeystoreFile
                storePassword = System.getenv("STORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS") ?: "upload"
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            // Kept off deliberately: R8/minify rules for this app have not been
            // verified with a real build yet. Enable only after a release build
            // with minify passes on a device/CI.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (releaseSigningReady) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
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
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.coil.compose)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)
    implementation(libs.okhttp)
    implementation(libs.play.services.auth)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
