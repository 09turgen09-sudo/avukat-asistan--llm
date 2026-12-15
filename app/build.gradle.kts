// Android uygulaması (MVP). Derlemek için Android SDK gerekir (Android Studio ile gelir).
// Komut: ./gradlew :app:assembleRelease   → app/build/outputs/apk/release/app-release.apk
plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

android {
    namespace = "tr.avukatasistan.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "tr.avukatasistan.app"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        // Hedef telefonlar (Galaxy A33, M31s) 64 bit ARM; APK küçük kalsın diye yalnızca bu mimari.
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Kişisel kullanım için hata ayıklama anahtarıyla imzalanır. Release derlemesi "debuggable" değildir,
            // yani adb ile uygulama verisine erişilemez. Play Store'a çıkılırsa gerçek imza anahtarı tanımlanmalı.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true }

    packaging {
        resources {
            excludes += listOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/DEPENDENCIES", "/META-INF/LICENSE*", "/META-INF/NOTICE*")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))

    // Cihaz içi LLM (Gemma 4 E2B .litertlm)
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.20.2")
    // PDF metni (Apache PDFBox'ın Android sürümü)
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    // Taranmış PDF / fotoğraf için cihaz içi OCR (model APK içinde, indirme yok)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
}
