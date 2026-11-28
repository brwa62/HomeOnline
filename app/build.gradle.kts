plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.homeonline.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.homeonline.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
    // کلیلی واژووکردنی جێگیر: بۆ ئەوەی ANDROID_ID هەمیشە هەمان بێت
    signingConfigs {
        create("ho") {
            storeFile = file("homeonline.jks")
            storePassword = "homeonline"
            keyAlias = "homeonline"
            keyPassword = "homeonline"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("ho") }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("ho")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.biometric:biometric:1.1.0")
}
