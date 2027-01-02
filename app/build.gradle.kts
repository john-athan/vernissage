import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The release key stays outside the repo (~/.config/vernissage-android): lose it and the app can no longer update itself.
val releaseKeys = File(System.getProperty("user.home"), ".config/vernissage-android/keystore.properties")
    .takeIf { it.exists() }?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }

android {
    namespace  = "dev.kaleve.vernissage"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "dev.kaleve.vernissage"
        minSdk        = 33
        targetSdk     = 36
        versionCode   = 5
        versionName   = "1.3"
    }

    signingConfigs {
        if (releaseKeys != null) create("release") {
            storeFile     = File(releaseKeys.getProperty("storeFile"))
            storePassword = releaseKeys.getProperty("storePassword")
            keyAlias      = releaseKeys.getProperty("keyAlias")
            keyPassword   = releaseKeys.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            signingConfig     = signingConfigs.findByName("release")
            isMinifyEnabled   = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // The release, shrunk and signed the same, but able to show over the lock screen: for driving it over adb.
        create("staging") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
        }
    }

    // LiteRT-LM loads its GPU kernels from the extracted .so files.
    packaging { jniLibs { useLegacyPackaging = true } }
    dependenciesInfo { includeInApk = false; includeInBundle = false }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
    buildFeatures { compose = true }
}

// F-Droid takes no proprietary Google libraries. LiteRT up to 2.4 pulled Play asset delivery (and through it
// WorkManager and the Play services stubs) for model packs delivered by the Play Store. 2.5 no longer asks
// for it; the exclusion stays so that a later update cannot put it into the APK unnoticed.
configurations.configureEach {
    exclude(group = "com.google.android.play")
    exclude(group = "com.google.android.gms")
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    // The critic: Gemma 4 E2B through Google's on-device runtime. Gemini Nano is closed to apps on most phones.
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
    // LiteRT-LM's LiteRT asks for guava 33.5.0, which has GHSA-xxph-c9ww-hj94 (fixed in 33.7.2). This only
    // raises the version of what is already brought; drop it once LiteRT asks for 33.7.2 or later itself.
    constraints {
        implementation("com.google.guava:guava:33.8.0-android") { because("GHSA-xxph-c9ww-hj94") }
    }

    // core/ is plain Kotlin: parsing and scoring run without a device
    testImplementation("junit:junit:4.13.2")
}

kotlin { jvmToolchain(21) }
