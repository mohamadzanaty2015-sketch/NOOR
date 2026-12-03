plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.noor.os"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.noor.os"
        minSdk = 26          // أندرويد 8 فأحدث
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // توقيع تجريبي حتى يمكن تثبيت نسخة release مباشرة؛ للنشر على Google Play استخدم مفتاحك الخاص
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
