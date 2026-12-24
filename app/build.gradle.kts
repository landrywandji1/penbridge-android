plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Auto build number: the number of git commits, so every push bumps the version
// with no manual edit. Falls back to 1 when git is unavailable (e.g. a tarball build).
val buildNumber: Int = try {
    val p = ProcessBuilder("git", "rev-list", "--count", "HEAD")
        .directory(rootDir)
        .start()
    p.inputStream.bufferedReader().readText().trim().toInt()
} catch (e: Exception) { 1 }

// Stable release signing. CI supplies these from GitHub Actions SECRETS (never committed): the
// keystore is decoded to PB_KEYSTORE_FILE and the passwords/alias come from env. When they are
// absent (e.g. a local developer build, or before the secrets are configured) the release falls
// back to the debug key so the build never breaks — but only a secret-signed build has a stable
// certificate that lets the in-app updater install over previous versions.
val pbKeystoreFile: String? = System.getenv("PB_KEYSTORE_FILE")
val pbKeystorePassword: String? = System.getenv("PB_KEYSTORE_PASSWORD")
val pbKeyAlias: String? = System.getenv("PB_KEY_ALIAS")
val pbKeyPassword: String? = System.getenv("PB_KEY_PASSWORD")
val hasReleaseSigning: Boolean = !pbKeystoreFile.isNullOrBlank() &&
    file(pbKeystoreFile).exists() &&
    !pbKeystorePassword.isNullOrBlank() &&
    !pbKeyAlias.isNullOrBlank() &&
    !pbKeyPassword.isNullOrBlank()

android {
    namespace = "ca.huprinsystems.penbridge"
    compileSdk = 35

    defaultConfig {
        applicationId = "ca.huprinsystems.penbridge"
        minSdk = 29
        targetSdk = 35
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(pbKeystoreFile!!)
                storePassword = pbKeystorePassword
                keyAlias = pbKeyAlias
                keyPassword = pbKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Prefer the stable release key (from CI secrets); fall back to the debug key so the
            // build still produces a signed, installable APK when no release key is configured.
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module"
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    // Provides the Theme.Material3.* XML parent used as the app's base (window) theme.
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // JSON (org.json) and TCP (java.net.Socket) come from the Android platform — no extra deps.
}
