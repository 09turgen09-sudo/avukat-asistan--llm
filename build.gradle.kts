// Android Gradle eklentisi ve Kotlin eklentisi aynı sınıf yükleyicide olmalı; bu yüzden AGP burada,
// yalnızca Android SDK varsa sınıf yoluna eklenir (bkz. settings.gradle.kts).
buildscript {
    val hasAndroidSdk = System.getenv("ANDROID_HOME") != null || System.getenv("ANDROID_SDK_ROOT") != null ||
        file("local.properties").let { it.exists() && it.readText().contains("sdk.dir") }
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        if (hasAndroidSdk) classpath("com.android.tools.build:gradle:8.13.0")
    }
}

plugins {
    kotlin("jvm") version "2.5.0" apply false
    kotlin("plugin.compose") version "2.5.0" apply false
}
