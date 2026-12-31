import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keystoreProps = Properties().apply {
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.isFile) {
        propsFile.inputStream().use(::load)
    }
}

fun signingValue(envKey: String, propKey: String): String? =
    System.getenv(envKey)?.takeIf { it.isNotBlank() }
        ?: keystoreProps.getProperty(propKey)?.takeIf { it.isNotBlank() }

val mxgStoreFilePath = signingValue("MXG_STORE_FILE", "storeFile") ?: "../keystore/mxg-shared.jks"
val mxgStoreFile = file(mxgStoreFilePath)
val mxgStorePassword = signingValue("MXG_STORE_PASSWORD", "storePassword")
val mxgKeyAlias = signingValue("MXG_KEY_ALIAS", "keyAlias")
val mxgKeyPassword = signingValue("MXG_KEY_PASSWORD", "keyPassword")
val hasMxgSigning = mxgStoreFile.isFile &&
    mxgStorePassword != null &&
    mxgKeyAlias != null &&
    mxgKeyPassword != null

android {
    namespace = "com.mxvrx.player"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mxvrx.player"
        minSdk = 26
        targetSdk = 35
        versionCode = 6
        versionName = "0.5.1"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (hasMxgSigning) {
            create("mxgShared") {
                storeFile = mxgStoreFile
                storePassword = mxgStorePassword
                keyAlias = mxgKeyAlias
                keyPassword = mxgKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasMxgSigning) {
                signingConfig = signingConfigs.getByName("mxgShared")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
            if (hasMxgSigning) {
                signingConfig = signingConfigs.getByName("mxgShared")
            }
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

    sourceSets {
        getByName("main") {
            jniLibs.srcDirs("src/main/jniLibs")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")

    // Compose Material 3 + Extended Icons + Adaptive WindowSizeClass
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material3:material3-window-size-class")
    implementation("androidx.compose.material:material-icons-extended")

    // DataStore Preferences
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Media3 / ExoPlayer backend (driven by our Rust HW/HW+/SW supervisor & Rust DSP)
    val media3Version = "1.5.0"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-exoplayer-dash:$media3Version")
    implementation("androidx.media3:media3-decoder:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media:media:1.7.0")
    // Real open-source FFmpeg audio decoder (AC3, EAC3, DTS, TrueHD, MLP, FLAC, Opus, Vorbis, ALAC, WMA)
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1")

    // Thumbnails & artwork
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

    // Watch Party Phase 1 (serverless encrypted async MQTT over TLS)
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")

    // Unit tests
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
