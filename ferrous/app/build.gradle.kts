plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

android {
    namespace = "com.sujalwagholikar.ferrous"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sujalwagholikar.ferrous"
        minSdk = 26          // Chaquopy's practical floor + Media3 needs; also covers 120Hz-capable devices
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        // Personal/sideloaded build: restrict to arm64-v8a only. This is
        // the single biggest APK-size lever available (see project notes
        // on Chaquopy's per-ABI cost) and every real Android phone from
        // the last ~7 years is arm64-v8a. x86_64 is only useful for
        // emulator testing — add it back locally via -PincludeEmulatorAbi
        // if you need to run this in an emulator rather than a device.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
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
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

chaquopy {
    defaultConfig {
        version = "3.11"

        pip {
            // --- metadata (SpotifyScraper, no OAuth) ---
            install("spotifyscraper")

            // --- Spotify track -> YouTube Music videoId ---
            install("ytmusicapi")

            // --- videoId -> playable googlevideo.com stream URL ---
            // Pinned to 9.5.1: releases 10.0+ depend on nodejs-wheel-binaries,
            // which must compile native code and cannot build on Chaquopy's
            // Android toolchain. 9.5.1 has the same YouTube(url, client=...)
            // API and the WEB_MUSIC / ANDROID_MUSIC / IOS clients that
            // resolver.py uses, so no code change is needed.
            install("pytubefix==9.5.1")

            // --- recommendation engine ---
            install("numpy")
            install("pandas")

            // ytmusicapi/pytubefix transitive needs that Chaquopy's
            // resolver sometimes needs pinned explicitly on Android:
            install("requests")
        }
    }

    // arm64-v8a only, matching the NDK abiFilters above — Chaquopy builds
    // a separate Python distribution per ABI, so this is where most of
    // the "unnecessary architectures" APK bloat would otherwise come from.
    productFlavors {
        // intentionally empty: single-ABI via defaultConfig + NDK filter above
    }
}

dependencies {
    // --- Compose BOM keeps all Compose artifact versions in lockstep ---
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.3.1")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // --- Media3 / ExoPlayer: the ONLY thing that touches audio playback ---
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")

    // --- image loading (Coil supports data: URIs, needed for monogram
    //     fallback avatars from ferrous_core/image_fallback.py) ---
    implementation("io.coil-kt:coil-compose:2.7.0")

    // --- local persistence for app-level prefs (theme, playback settings) ---
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // --- coroutines for bridging blocking Python calls off the main thread ---
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // --- SVG rendering for the splash animation (feanimation.svg) ---
    implementation("com.caverock:androidsvg-aar:1.4")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
