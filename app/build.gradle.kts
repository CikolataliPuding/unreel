plugins {
    id("com.android.application")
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

    buildTypes {
        release {
            isMinifyEnabled = false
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
