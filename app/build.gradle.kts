import java.util.Properties

plugins {
    id("com.android.application")
}

// Release imzalama bilgileri repo kökündeki keystore.properties dosyasından okunur.
// Bu dosya ve anahtarın kendisi ASLA git'e girmez (.gitignore). Şablon: keystore.properties.example.
// Dosya yoksa release imzasız derlenir: anahtarı olmayan bir bilgisayarda da derleme bozulmasın.
val keystorePropertiesFile: File = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) keystorePropertiesFile.inputStream().use { load(it) }
}

android {
    namespace = "com.unreel"
    // compileSdk: hangi API'lere karşı derlediğimiz (SDK'da kurulu en yeni platform).
    // targetSdk: uygulamanın hangi sürüm davranışlarını kabul ettiği; bilinçli olarak 34'te tutuyoruz.
    compileSdk = 37

    defaultConfig {
        applicationId = "com.unreel"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        // BuildConfig.DEBUG ile hata ayıklama loglarını sadece debug sürümde açıyoruz.
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            // Kural dosyası repo kökündeki rules/ klasöründe durur (uzaktan çekilen de bu).
            // Aynı klasörü assets olarak paketleyerek iki kopya tutmaktan kaçınıyoruz.
            assets.srcDir("../rules")
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Her sürüm AYNI anahtarla imzalanmalı; yoksa telefonlar güncellemeyi kabul etmez.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    // Kotlin'in jvmTarget'ı built-in Kotlin'de buradaki targetCompatibility'den otomatik alınır.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Sadece test bağımlılıkları; APK'ya girmezler.
    // org.json: Android'in org.json'ı JVM birim testlerinde boş stub'dır, gerçek sürüm gerekir.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
