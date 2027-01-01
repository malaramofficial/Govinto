plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.devtools.ksp)
    alias(libs.plugins.google.services)
}

// Order voice tune: mp3 repo me base64 text ke roop me hai
// (src/main/sound/govinto_order_voice.mp3.b64) kyunki GitHub push
// binary file nahi leta. Build ke samay decode hokar res/raw ban jata
// hai, taaki R.raw.govinto_order_voice notification sound ban sake.
val decodeOrderSound by tasks.registering {
    val input = file("src/main/sound/govinto_order_voice.mp3.b64")
    val outputDir = layout.buildDirectory.dir("generated/res/orderSound/raw")
    inputs.file(input)
    outputs.dir(outputDir)
    doLast {
        val out = outputDir.get().asFile
        out.mkdirs()
        val decoded = java.util.Base64.getMimeDecoder()
            .decode(input.readText())
        java.io.File(out, "govinto_order_voice.mp3").writeBytes(decoded)
    }
}
tasks.named("preBuild") { dependsOn(decodeOrderSound) }
tasks.matching {
    it.name.startsWith("merge") && it.name.endsWith("Resources")
}.configureEach { dependsOn(decodeOrderSound) }

android {
    namespace = "com.aistudio.govinto.vendor"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.govinto.vendor"
        minSdk = 24
        targetSdk = 35
        versionCode = 4
        versionName = "1.2"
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
    // Release signing needs this app's OWN upload keystore — do not reuse
    // the customer app's keystore file. Vendor CI decodes it from the
    // VENDOR_RELEASE_KEYSTORE_* secrets to my-upload-key.jks and builds
    // debug + signed release APKs. A release build without the keystore
    // FAILS (below) instead of silently debug-signing; local debug
    // builds are unaffected.
    val releaseKeystoreFile = file("${rootDir}/my-upload-key.jks")
    // Scoped to THIS module: another app's release build on the same
    // tree must not trip this module's guard.
    val releaseTaskRequested = gradle.startParameter.taskNames.any {
        it.contains("Release") && (it.startsWith(":vendor:") || !it.startsWith(":"))
    }
    if (releaseTaskRequested && !releaseKeystoreFile.exists()) {
        throw GradleException(
            "Vendor release build needs the upload keystore at " +
                "${releaseKeystoreFile.path} (CI decodes it from the " +
                "VENDOR_RELEASE_KEYSTORE_BASE64 secret). Refusing to " +
                "silently debug-sign a release APK. Debug builds still work."
        )
    }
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
            // (Room, Firebase, org.json, BuildConfig keeps). Vendor CI
            // builds this signed release APK on every vendor push; still
            // test it on a device before shipping to Play.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Never a silent debug-sign fallback: a requested release
            // build without the keystore already failed above.
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    sourceSets {
        getByName("main") {
            res.srcDir(layout.buildDirectory.dir("generated/res/orderSound").get().asFile)
        }
    }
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
