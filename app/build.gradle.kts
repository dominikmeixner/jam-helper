plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing comes from environment variables set by the GitHub Actions workflow.
// Local builds without them fall back to the debug key.
val keystorePath: String? = System.getenv("JAM_KEYSTORE_PATH")

android {
    namespace = "at.meixner.jamhelper"
    compileSdk = 35

    defaultConfig {
        applicationId = "at.meixner.jamhelper"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("JAM_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("JAM_VERSION_NAME") ?: "0.1.0-dev"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("JAM_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("JAM_KEY_ALIAS")
                keyPassword = System.getenv("JAM_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (keystorePath != null) signingConfigs.getByName("release")
            else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        allWarningsAsErrors = false
    }
    lint {
        abortOnError = true
        warningsAsErrors = false
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    // org.json is part of Android, but JVM unit tests need a real implementation.
    testImplementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}
