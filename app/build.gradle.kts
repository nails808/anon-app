plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
    id("com.google.dagger.hilt.android")
    id("org.jetbrains.kotlin.plugin.serialization")
}

import java.util.Properties
import java.io.File

android {
    namespace = "com.anon.privacy"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.anon.privacy"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "3.0.0"

        // Build config injection for secrets (secrets.properties or -P).
        // secrets.properties (repo root, gitignored) is loaded if present; -P project
        // properties take priority over secrets.properties. No hardcoded secret defaults.
        val secretsFile = rootProject.file("secrets.properties")
        val secrets = Properties()
        if (secretsFile.exists()) {
            secretsFile.inputStream().use { secrets.load(it) }
        }

        fun resolveSecret(key: String, default: String? = null): String? {
            return project.findProperty(key)?.toString()
                ?: secrets.getProperty(key)
                ?: default
        }

        fun cString(value: String?): String {
            return "\"${value?.replace("\\", "\\\\")?.replace("\"", "\\\"") ?: ""}\""
        }

        val c2Url = resolveSecret("C2_URL", "https://anon-c2.example.workers.dev")!!
        val apiBase = resolveSecret("API_BASE", "https://anon-c2.example.workers.dev")!!
        val deviceSecret = resolveSecret("DEVICE_SECRET") // no fallback default

        buildConfigField("String", "C2_URL", cString(c2Url))
        buildConfigField("String", "API_BASE", cString(apiBase))
        buildConfigField("String", "DEVICE_SECRET", cString(deviceSecret))
    }

    signingConfigs {
        create("release") {
            // Populated via secrets.properties / -P injection by CI; not committed.
            val props = Properties()
            val keyFile = rootProject.file("key.properties")
            if (keyFile.exists()) {
                keyFile.inputStream().use { props.load(it) }
                storeFile = file(props.getProperty("storeFile", ""))
                storePassword = props.getProperty("storePassword", "")
                keyAlias = props.getProperty("keyAlias", "")
                keyPassword = props.getProperty("keyPassword", "")
            }
        }
    }

    buildTypes {
        release {
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                file("../../proguard-rules.pro")
            )
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            // No explicit signing config: Gradle uses its own auto-generated
            // default debug keystore ($HOME/.android/debug.keystore).
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    kotlinOptions {
        jvmTarget = "1.8"
        freeCompilerArgs = freeCompilerArgs + "-opt-in=androidx.compose.material.ExperimentalMaterialApi"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.11"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1,LICENSE}"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.00"))

    // Compose + Material 3
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.material:material-ripple")

    // Material 3 View library — provides Theme.Material3.Dark.NoActionBar
    // used by the XML splash theme. Compose UI uses AnonTheme.kt directly.
    implementation("com.google.android.material:material:1.12.0")

    // Navigation Compose
    implementation("androidx.navigation:navigation-compose:2.8.2")

    // Hilt DI
    implementation("com.google.dagger:hilt-android:2.51.1")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    kapt("com.google.dagger:hilt-android-compiler:2.51.1")

    // OkHttp
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // DataStore Preferences
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // EncryptedSharedPreferences (security-crypto)
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Google Fonts Compose (Orbitron, DM Sans)
    // NOTE: Not actually used — AnonTheme.kt uses FontFamily.Default fallback.
    // Add Orbitron/DM Sans TTF files to app/src/main/res/font/ and wire them into
    // AnonTypography, then re-add this dependency if needed.
    // implementation("com.google.android.gms:play-services-fonts:17.0.0")
    implementation("androidx.core:core-ktx:1.13.1")

    // Lifecycle / Coroutines
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    // debugImplementation("androidx.compose.material:material-window-size-class")
    // NOTE: Not used in UI code. Re-add with version if windowSizeClass is needed.
}

android {
    sourceSets {
        getByName("debug") {
            res {
                srcDirs("src/main/res")
            }
        }
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
    kotlinOptions {
        freeCompilerArgs = freeCompilerArgs + "-opt-in=androidx.compose.material.ExperimentalMaterialApi"
    }
}
