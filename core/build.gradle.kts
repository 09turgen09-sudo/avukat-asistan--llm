// Saf Kotlin/JVM kütüphanesi: Android'de doğrudan kullanılabilir (harici bağımlılık yok).
plugins {
    kotlin("jvm")
}

// Android uyumu için Java 17 bayt kodu üretilir.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

// Uydurma test belgeleri (tools/sahte-belgeler/uret.py ile üretilir).
sourceSets["test"].resources.srcDir(rootProject.file("testdata"))
