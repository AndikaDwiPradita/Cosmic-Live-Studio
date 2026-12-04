plugins {
    id("com.android.application") version "7.4.2"
    id("org.jetbrains.kotlin.android") version "1.7.20"
}

android {
    namespace = "com.cosmic.livestudio"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.cosmic.livestudio"
        minSdk = 26
        targetSdk = 33
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
    }

    buildFeatures {
        compose = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.3.2"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    sourceSets {
        getByName("main") {
            assets {
                srcDirs("src/main/assets")
            }
        }
    }

    lint {
        disable += setOf("MissingPermission", "InlinedApi", "ObsoleteLintCustomCheck")
    }
}

dependencies {
    // Compose 1.3.0 (compatible with Kotlin 1.7.20 + Compiler 1.3.2)
    implementation("androidx.activity:activity-compose:1.4.0")
    implementation("androidx.compose.ui:ui:1.3.0")
    implementation("androidx.compose.ui:ui-graphics:1.3.0")
    implementation("androidx.compose.ui:ui-tooling-preview:1.3.0")
    implementation("androidx.compose.material3:material3:1.1.0")
    implementation("androidx.compose.runtime:runtime:1.3.0")
    implementation("androidx.compose.foundation:foundation:1.3.0")

    // Lifecycle
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.5.1")

    // Conscrypt for TLS 1.3 Wireless Debugging pairing (Android 11+)
    implementation("org.conscrypt:conscrypt-android:2.5.2")

    // BouncyCastle for X.509 RSA 2048-bit certs & SPAKE2+ pairing protocol
    implementation("org.bouncycastle:bcprov-jdk18on:1.78.1")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.78.1")

    debugImplementation("androidx.compose.ui:ui-tooling:1.3.0")
}
