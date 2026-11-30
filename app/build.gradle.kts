import java.util.Properties

apply(from = "mediapipe-models.gradle.kts")

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

/**
 * Local signing and API credentials, read from a gitignored `keystore.properties` at the
 * repository root. CI supplies the same values through environment variables instead, so
 * no secret ever needs to be committed for a release build to work.
 */
val localProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

/** Environment first (CI), then keystore.properties (local), then a default. */
fun secret(name: String, default: String = ""): String =
    System.getenv(name) ?: localProperties.getProperty(name) ?: default


/**
 * The Web OAuth client of Squeeze's own Google Cloud project (71286678065), so Google's
 * consent screen shows Squeeze's name. The Android clients must be registered in the same
 * project; see README "Google Drive backup setup".
 */
val googleWebClientId = "71286678065-4occld8qvre6itvgecp2mmrdeoqka9qe.apps.googleusercontent.com"

val releaseKeystorePath = secret("KEYSTORE_FILE")
val hasReleaseSigning = releaseKeystorePath.isNotBlank() && file(releaseKeystorePath).exists()

android {
    namespace = "com.squeeze.app"
    compileSdk = 36

    defaultConfig {
        // The Play Store ID. com.squeeze.app was already taken on Play; this is squeeze.fit
        // reversed. The Kotlin namespace above stays com.squeeze.app; only the ID changes.
        applicationId = "fit.squeeze.app"
        minSdk = 26
        // Play requires new apps and updates to target the latest Android within a year of
        // its release; Android 16 is API 36.
        targetSdk = 36

        // Overridable from CI so a tagged release can stamp a build number without a commit.
        versionCode = secret("VERSION_CODE", "1").toInt()
        versionName = secret("VERSION_NAME", "1.1.0")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // **64-bit ARM only.** Three libraries here carry native code — ONNX Runtime for the
        // on-device model, MediaPipe, SQLCipher — and each ships a copy per processor type.
        // Four types meant four copies, most of the non-model weight of the APK, for x86
        // emulators and 32-bit phones. Every phone Play has required 64-bit support on since
        // 2019 runs arm64-v8a. Add "x86_64" here to run on an emulator.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }


        // Squeeze Pro is on sale: the squeeze_pro subscription (monthly and yearly, each with a
        // 7-day free trial) is active in Play Console. false makes every feature free and hides
        // the paywall and Pro card.
        buildConfigField("boolean", "PRO_ON_SALE", "true")

        // Play Console licensing key, used by PurchaseVerifier. Blank disables local
        // verification and falls back to trusting the Play Store's own response, which is
        // the right behaviour for a debug build with no Play Console behind it.
        buildConfigField("String", "PLAY_PUBLIC_KEY", "\"${secret("PLAY_PUBLIC_KEY")}\"")

        // The *Web* OAuth client ID from the Google Cloud project, used by Sign in with
        // Google for Drive backup. Not a secret (it ships in every APK that uses it), so it
        // has a committed default; blank disables Google sign-in rather than breaking it.
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${secret("GOOGLE_WEB_CLIENT_ID", googleWebClientId)}\"")

    }

    signingConfigs {
        // A fixed debug key instead of each machine's auto-generated one, so the SHA-1
        // registered for Google sign-in (Drive backup) matches every debug build, CI's
        // included. It is debug-only and public by design: it proves nothing about who built
        // the APK, and the release key stays secret.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            // Guarded: configuring a signing config with null paths fails the build outright,
            // so an unconfigured clone must skip it rather than half-populate it.
            if (hasReleaseSigning) {
                storeFile = file(releaseKeystorePath)
                storePassword = secret("KEYSTORE_PASSWORD")
                keyAlias = secret("KEY_ALIAS")
                keyPassword = secret("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")

            // Without credentials this produces an unsigned release build, which is still
            // useful for checking that R8 and resource shrinking behave. CI always has them.
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else null
        }
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

// Room exports its schema so migrations can be diffed and tested. Without a location set
// the export is a build warning and the schema is silently lost, which matters here: cloud
// backup is optional, so for most users a botched migration is unrecoverable data loss.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // All measurement, trend and programming logic lives here, free of Android types.
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.sqlcipher)
    implementation(libs.androidx.sqlite)
    implementation(libs.tink.android)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)

    implementation(libs.billing.ktx)
    implementation(libs.health.connect)

    implementation(libs.mediapipe.tasks.vision)
    implementation(libs.onnxruntime.android)
    implementation(libs.play.review.ktx)
    implementation(libs.play.app.update.ktx)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.camera.video)
    implementation(libs.androidx.exifinterface)

    // Optional Google Drive backup: Sign in with Google, then drive.appdata authorisation.
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.play.services.auth)

    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit)
}
