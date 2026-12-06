import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

/**
 * Release signing key, from environment variables (CI) or an untracked keystore.properties file (local).
 * See docs/RELEASING.md. Without a key, release builds fall back to the debug key so they still install.
 */
val signing: Map<String, String?> = run {
    val local = Properties()
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { local.load(it) }
    fun value(env: String, prop: String): String? = System.getenv(env) ?: local.getProperty(prop)
    mapOf(
        "storeFile" to value("WAKEMEIF_KEYSTORE", "storeFile"),
        "storePassword" to value("WAKEMEIF_KEYSTORE_PASSWORD", "storePassword"),
        "keyAlias" to value("WAKEMEIF_KEY_ALIAS", "keyAlias"),
        "keyPassword" to value("WAKEMEIF_KEY_PASSWORD", "keyPassword"),
    )
}
val hasReleaseKey = signing.values.all { !it.isNullOrBlank() }

android {
    namespace = "com.wakemeif"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.wakemeif"
        minSdk = 29
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = rootProject.file(signing.getValue("storeFile")!!)
                storePassword = signing["storePassword"]
                keyAlias = signing["keyAlias"]
                keyPassword = signing["keyPassword"]
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKey) {
                signingConfigs.getByName("release")
            } else {
                logger.warn("WakeMeIf: no release key configured, signing the release build with the debug key")
                signingConfigs.getByName("debug")
            }
        }
    }

    // The language can be picked inside the app, so every translation must ship with every install.
    bundle {
        language {
            enableSplit = false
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

// Intentionally no library dependencies: the app only uses the Android SDK.
// The libraries below are for unit tests only and never ship in the APK.
dependencies {
    testImplementation("junit:junit:4.13.2")
    // Android's org.json is an empty stub in JVM unit tests; use the real one there.
    testImplementation("org.json:json:20240303")
}
