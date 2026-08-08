plugins {
    id("com.android.application")
}

android {
    namespace = "eu.pierami.cattracker"
    compileSdk = 36

    defaultConfig {
        applicationId = "eu.pierami.cattracker"
        minSdk = 26
        targetSdk = 36
        versionCode = 31
        versionName = "1.30"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
