// Saf Kotlin/JVM kütüphanesi: Android'de doğrudan kullanılabilir. Tek harici bağımlılık Zemberek (yazım denetimi).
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
    // Türkçe yazım denetimi (sözlük + biçimbilim), internetsiz. Bkz. tr.avukatasistan.yazim.
    // 0.17.1: Java 8 bayt kodu (Android uyumlu); 0.18+ Java 21 gerektiriyor.
    implementation("zemberek-nlp:zemberek-normalization:0.17.1")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

// Uydurma test belgeleri (tools/sahte-belgeler/uret.py ile üretilir).
sourceSets["test"].resources.srcDir(rootProject.file("testdata"))
