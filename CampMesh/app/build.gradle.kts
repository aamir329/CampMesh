plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.campmesh.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.campmesh.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 10
        versionName = "1.5.4"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-nearby:19.0.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.webkit:webkit:1.12.1")
    // Hev tun2socks translates Android VPN packets into SOCKS5 TCP/UDP sessions.
    implementation("com.zaneschepke:hevtunnel:1.0.0")
}
