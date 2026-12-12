plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.cyrinux.notifclaw"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.cyrinux.notifclaw"
        minSdk = 29
        targetSdk = 35
        versionCode = 5
        versionName = "0.1.4"
    }

    // Release signing from the environment; otherwise the debug key, so it installs as-is.
    val keystore = System.getenv("NOTIFCLAW_KEYSTORE")?.takeIf { it.isNotBlank() }?.let(::file)
    signingConfigs {
        if (keystore != null && keystore.exists()) {
            create("release") {
                storeFile = keystore
                storePassword = System.getenv("NOTIFCLAW_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("NOTIFCLAW_KEY_ALIAS")
                keyPassword = System.getenv("NOTIFCLAW_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // Real org.json for JVM tests; the android.jar stub only returns defaults.
    testImplementation("org.json:json:20240303")
}
