rootProject.name = "avukat-asistan"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

include(":core", ":pdf-jvm")

// Android uygulaması yalnızca Android SDK kuruluysa derlenir (local.properties'te sdk.dir ya da ANDROID_HOME).
// Böylece SDK olmayan bilgisayarda da `./gradlew test` çekirdek testlerini çalıştırır.
val hasAndroidSdk = providers.environmentVariable("ANDROID_HOME").isPresent ||
    providers.environmentVariable("ANDROID_SDK_ROOT").isPresent ||
    file("local.properties").let { it.exists() && it.readText().contains("sdk.dir") }
if (hasAndroidSdk) include(":app")
