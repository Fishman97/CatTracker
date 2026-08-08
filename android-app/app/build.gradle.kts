plugins {
    id("com.android.application")
}

android {
    namespace = "it.pierami.cattracker"
    compileSdk = 36

    defaultConfig {
        applicationId = "it.pierami.cattracker"
        minSdk = 26
        targetSdk = 36
        versionCode = 18
        versionName = "1.17"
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
