plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.fbsaver"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.fbsaver"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        // Oppo Reno13 F is arm64. Keeps the APK smaller.
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    signingConfigs {
        create("sideload") {
            // App-specific key kept in the repo on purpose so every build is signed the
            // same way and updates install over the old version. Not a secret.
            storeFile = file("sideload.jks")
            storePassword = "fbdlsideload"
            keyAlias = "fbdl"
            keyPassword = "fbdlsideload"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("sideload")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("sideload")
        }
    }

    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("io.github.junkfood02.youtubedl-android:library:0.18.1")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:0.18.1")
    testImplementation("junit:junit:4.13.2")
}
