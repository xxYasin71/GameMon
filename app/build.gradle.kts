plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.gamemon.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.gamemon.app"
        minSdk = 30
        targetSdk = 35
        versionCode = 6
        versionName = "3.2.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Kendi anahtarın yoksa debug anahtarıyla imzalanır; doğrudan kurulabilir.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
