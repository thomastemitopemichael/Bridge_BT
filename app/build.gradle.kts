plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.mikedev.bridgebt"
    compileSdk = 34

    // CI passes -PbridgeVersionCode / -PbridgeVersionName (see .github/workflows/android.yml)
    val resolvedVersionCode = providers.gradleProperty("bridgeVersionCode")
        .orElse(providers.environmentVariable("BRIDGE_VERSION_CODE"))
        .map { it.toIntOrNull()?.coerceAtLeast(1) ?: 1 }
        .getOrElse(1)
    val resolvedVersionName = providers.gradleProperty("bridgeVersionName")
        .orElse(providers.environmentVariable("BRIDGE_VERSION_NAME"))
        .map { it.ifBlank { "1.0.0" } }
        .getOrElse("1.0.0")

    defaultConfig {
        applicationId = "com.mikedev.bridgebt"
        // BluetoothHidDevice (acting as a keyboard/mouse) exists from API 28.
        minSdk = 28
        targetSdk = 34
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName
        vectorDrawables.useSupportLibrary = true
    }

    // Stable debug key prepared by CI (debug.keystore in the repo root). Falls back to the
    // default Android debug key when the file is absent (e.g. local Android Studio builds).
    signingConfigs {
        create("ciDebug") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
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
            if (file("${rootDir}/debug.keystore").exists()) {
                signingConfig = signingConfigs.getByName("ciDebug")
            }
        }
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.2")

    // Compose
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Shortcut persistence (JSON)
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
