plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.devtools.ksp)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.aistudio.govinto.vendor"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aistudio.govinto.vendor"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Cloudinary values come from gradle.properties / local.properties / env,
        // never from hardcoded source. Same cloud + unsigned preset as the
        // customer app (see Govinto README); restrict the preset in the
        // Cloudinary dashboard (folder govinto/vendor/products, images only,
        // max size) because anyone with the preset can upload.
        val cloudinaryCloudName: String = (project.findProperty("CLOUDINARY_CLOUD_NAME") as String?)
            ?: System.getenv("CLOUDINARY_CLOUD_NAME") ?: "dsnetrfzy"
        val cloudinaryUploadPreset: String = (project.findProperty("CLOUDINARY_UPLOAD_PRESET") as String?)
            ?: System.getenv("CLOUDINARY_UPLOAD_PRESET") ?: "govinto_upload"
        buildConfigField("String", "CLOUDINARY_CLOUD_NAME", "\"$cloudinaryCloudName\"")
        buildConfigField("String", "CLOUDINARY_UPLOAD_PRESET", "\"$cloudinaryUploadPreset\"")
    }
    // Release signing only applies when the upload keystore exists. CI builds
    // the debug APK only. A real release needs its OWN upload keystore for
    // this applicationId — do not reuse the customer app's keystore file
    // without creating a separate key for this app.
    val releaseKeystoreFile = file("${rootDir}/my-upload-key.jks")
    signingConfigs {
        // Stable debug signing for the vendor app. Vendor CI decodes ONE
        // stable debug keystore from the VENDOR_DEBUG_KEYSTORE_BASE64
        // secret and exports VENDOR_DEBUG_KEYSTORE_PATH / _PASSWORD /
        // _KEY_ALIAS / _KEY_PASSWORD (see .github/workflows/vendor.yml).
        // That keystore's SHA-1 is registered in Firebase, so Google
        // Sign-In works in CI debug builds — the default debug keystore is
        // fresh on every CI runner, so its SHA-1 would change each build.
        // Without those env vars the default debug keystore is used, so
        // local Android Studio builds keep working unchanged.
        getByName("debug") {
            val debugKeystorePath = System.getenv("VENDOR_DEBUG_KEYSTORE_PATH")
            if (!debugKeystorePath.isNullOrBlank()) {
                storeFile = file(debugKeystorePath)
                storePassword = System.getenv("VENDOR_DEBUG_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("VENDOR_DEBUG_KEY_ALIAS") ?: "vendor-debug"
                keyPassword = System.getenv("VENDOR_DEBUG_KEY_PASSWORD")
            }
        }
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
            // Minify (R8) is ON. Rules are in vendor/proguard-rules.pro
            // (Room, Firebase, org.json, BuildConfig keeps). NOTE: Vendor CI
            // only builds the debug APK, so a release build has NOT been
            // verified by CI — run ./gradlew :vendor:assembleRelease and
            // test the release APK on a device before shipping.
            isMinifyEnabled = true
            isShrinkResources = true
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
