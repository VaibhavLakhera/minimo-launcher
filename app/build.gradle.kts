plugins {
    id("com.android.application")
    id("com.google.dagger.hilt.android")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.compose")
    id("androidx.room")
}

android {
    namespace = "com.minimo.launcher"
    compileSdk = 37

    // Pinned so release APKs strip native libs the same way as F-Droid's build (its recipe uses `ndk: 28.2.13676358`).
    // If you change this, update the `ndk:` line in F-Droid's metadata too.
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "com.minimo.launcher"
        minSdk = 26
        targetSdk = 37
        versionCode = 186
        versionName = "1.40.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        // The languages Minimo is translated to. Without this the libraries' translations for every
        // other language are packaged too. Add new languages here and in locales_config.xml.
        localeFilters += listOf("af", "ar", "de", "en-rGB", "en-rUS", "es", "it", "nl", "ru")
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    flavorDimensions += "store"
    productFlavors {
        create("foss") {
            dimension = "store"
        }
        create("playStore") {
            dimension = "store"
        }
    }

    buildTypes {
        debug {
        }

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Don't embed the git commit in the APK, so F-Droid's rebuild of a release tag
            // matches the APK we sign, even if it was built from a different commit with the same code.
            vcsInfo {
                include = false
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    dependenciesInfo {
        // Disables dependency metadata when building APKs (for IzzyOnDroid/F-Droid)
        includeInApk = false
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/**/LICENSE*",
                "/META-INF/*.version",
                // Only read by Kotlin reflection and debuggers.
                "/META-INF/**/*.kotlin_module",
                "/kotlin/**",
                "/DebugProbesKt.bin",
                "/kotlin-tooling-metadata.json"
            )
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

val playStoreImplementation by configurations

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))

    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-graphics")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.navigation:navigation-compose:2.10.2")

    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")

    implementation("com.google.dagger:hilt-android:2.60.1")
    ksp("com.google.dagger:hilt-compiler:2.60.1")
    implementation("androidx.hilt:hilt-navigation-compose:1.4.0")

    implementation("androidx.room:room-runtime:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")

    implementation("androidx.datastore:datastore-preferences:1.2.1")

    implementation("com.jakewharton.timber:timber:5.0.1")

    playStoreImplementation("com.android.billingclient:billing-ktx:9.1.0")
    playStoreImplementation("com.google.android.play:review-ktx:2.0.2")
}
