plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
    id("com.google.dagger.hilt.android")
    id("org.jetbrains.kotlin.plugin.serialization")
}

import java.net.URI
import java.util.Properties

android {
    namespace = "com.anon.privacy"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.anon.privacy"
        minSdk = 24
        targetSdk = 35

        // Build config injection for secrets (secrets.properties or -P).
        // secrets.properties (repo root, gitignored) is loaded if present; -P project
        // properties take priority over secrets.properties. No hardcoded secret defaults.
        val secretsFile = rootProject.file("secrets.properties")
        val secrets = Properties()
        if (secretsFile.exists()) {
            secretsFile.inputStream().use { secrets.load(it) }
        }

        fun resolveSecret(key: String, default: String? = null): String? {
            return project.findProperty(key)?.toString()?.takeIf { it.isNotBlank() }
                ?: System.getenv(key)?.takeIf { it.isNotBlank() }
                ?: secrets.getProperty(key)?.takeIf { it.isNotBlank() }
                ?: default
        }

        fun cString(value: String?): String {
            return "\"${value?.replace("\\", "\\\\")?.replace("\"", "\\\"") ?: ""}\""
        }

        fun resolveGitSha(): String {
            val envSha = System.getenv("GITHUB_SHA")?.trim().orEmpty()
            if (envSha.isNotEmpty()) return envSha

            val propertySha = project.findProperty("GIT_SHA")?.toString()?.trim().orEmpty()
            if (propertySha.isNotEmpty()) return propertySha

            return try {
                val process = ProcessBuilder("git", "rev-parse", "HEAD")
                    .directory(rootProject.projectDir)
                    .redirectErrorStream(true)
                    .start()
                val output = process.inputStream.bufferedReader().readText().trim()
                process.waitFor()
                if (process.exitValue() == 0) {
                    output.lineSequence().firstOrNull().orEmpty()
                } else {
                    ""
                }
            } catch (_: Exception) {
                ""
            }
        }

        val configuredVersionCode =
            project.findProperty("VERSION_CODE")?.toString()?.toIntOrNull()
                ?: System.getenv("VERSION_CODE")?.toIntOrNull()
                ?: 1
        versionCode = configuredVersionCode.coerceAtLeast(1)
        versionName = "3.0.0"

        val c2Url = resolveSecret("C2_URL", "https://anon-c2.example.workers.dev")!!
        val apiBase = resolveSecret("API_BASE", "https://anon-c2.example.workers.dev")!!
        val deviceSecret = resolveSecret("DEVICE_SECRET") // no fallback default

        buildConfigField("String", "C2_URL", cString(c2Url))
        buildConfigField("String", "API_BASE", cString(apiBase))
        buildConfigField("String", "DEVICE_SECRET", cString(deviceSecret))
        buildConfigField("String", "GIT_SHA", cString(resolveGitSha()))
    }

    signingConfigs {
        // Populated via key.properties by CI from GitHub secrets; not committed.
        // When present, the same stable key signs both debug and release builds so
        // sideloaded updates keep the same certificate and install over prior builds.
        val keyProps = Properties()
        val keyFile = rootProject.file("key.properties")
        val hasKeyProps = keyFile.exists()
        if (hasKeyProps) {
            keyFile.inputStream().use { keyProps.load(it) }
        }

        create("release") {
            if (hasKeyProps) {
                storeFile = file(keyProps.getProperty("storeFile", ""))
                storePassword = keyProps.getProperty("storePassword", "")
                keyAlias = keyProps.getProperty("keyAlias", "")
                keyPassword = keyProps.getProperty("keyPassword", "")
            }
        }
        getByName("debug").apply {
            if (hasKeyProps) {
                storeFile = project.file(keyProps.getProperty("storeFile", ""))
                storePassword = keyProps.getProperty("storePassword", "")
                keyAlias = keyProps.getProperty("keyAlias", "")
                keyPassword = keyProps.getProperty("keyPassword", "")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                file("../proguard-rules.pro")
            )
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            // Uses the default debug keystore locally, or the stable CI keystore
            // from key.properties when present (see signingConfigs above).
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs = freeCompilerArgs + listOf(
            
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api"
        )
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

// Generate network_security_config.xml from the configured C2_URL host so the
// Worker domain comes from secrets (-P, environment, or secrets.properties)
// instead of being hardcoded in a static resource.
val networkSecurityConfigDir = layout.buildDirectory.dir("generated/res/networkSecurityConfig")
val generateNetworkSecurityConfig by tasks.registering {
    outputs.dir(networkSecurityConfigDir)
    doLast {
        val props = Properties()
        val secretsFile = rootProject.file("secrets.properties")
        if (secretsFile.exists()) {
            secretsFile.inputStream().use { props.load(it) }
        }
        val c2Url = project.findProperty("C2_URL")?.toString()?.takeIf { it.isNotBlank() }
            ?: System.getenv("C2_URL")?.takeIf { it.isNotBlank() }
            ?: props.getProperty("C2_URL")?.takeIf { it.isNotBlank() }
            ?: "https://anon-c2.example.workers.dev"
        val host = URI(c2Url).host ?: "anon-c2.example.workers.dev"
        val outDir = networkSecurityConfigDir.get().asFile
        val xmlDir = File(outDir, "xml").apply { mkdirs() }
        File(xmlDir, "network_security_config.xml").writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <network-security-config>
                <domain-config cleartextTrafficPermitted="false">
                    <domain includeSubdomains="true">$host</domain>
                    <domain includeSubdomains="true">nominatim.openstreetmap.org</domain>
                    <trust-anchors>
                        <certificates src="system" />
                    </trust-anchors>
                </domain-config>
            </network-security-config>
            """.trimIndent() + "\n"
        )
    }
}
android.sourceSets.getByName("main").res.srcDir(networkSecurityConfigDir)
tasks.named("preBuild") {
    dependsOn(generateNetworkSecurityConfig)
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.00"))

    // Compose + Material 3
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.2")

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

    implementation("androidx.core:core-ktx:1.13.1")

    // Lifecycle / Coroutines
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    kotlinOptions {
        freeCompilerArgs = freeCompilerArgs + listOf(
            
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api"
        )
    }
}
