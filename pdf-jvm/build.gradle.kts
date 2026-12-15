// PDF metin çıkarma, masaüstü/JVM sürümü (Apache PDFBox).
// Android'de aynı kod com.tom-roush:pdfbox-android ile çalışır (bkz. docs/02-maskeleme-cekirdegi.md).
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
    implementation(project(":core"))
    implementation("org.apache.pdfbox:pdfbox:3.0.8")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}

// Uydurma test belgeleri (tools/sahte-belgeler/uret.py ile üretilir).
sourceSets["test"].resources.srcDir(rootProject.file("testdata"))
