import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) {
        f.inputStream().use { load(it) }
    }
}

fun propOrEnv(propKey: String, envKey: String): String {
    return (localProps.getProperty(propKey) ?: System.getenv(envKey) ?: "").trim()
}

fun escapeBuildConfig(value: String): String {
    return value.replace("\\", "\\\\").replace("\"", "\\\"")
}

android {
    namespace = "com.r34browser.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.r34browser.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 24
        versionName = "2.8.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        create("release") {
            val storePath = propOrEnv("signing.storeFile", "RELEASE_STORE_FILE")
            val storePass = propOrEnv("signing.storePassword", "RELEASE_STORE_PASSWORD")
            val alias = propOrEnv("signing.keyAlias", "RELEASE_KEY_ALIAS")
            val keyPass = propOrEnv("signing.keyPassword", "RELEASE_KEY_PASSWORD")
            if (storePath.isNotBlank()) {
                val keystoreFile = file(storePath)
                if (!keystoreFile.exists()) {
                    throw GradleException("Configured release keystore file does not exist: ${keystoreFile.absolutePath}")
                }
                if (storePass.isBlank() || alias.isBlank()) {
                    throw GradleException("Release keystore configured without storePassword or keyAlias")
                }
                storeFile = keystoreFile
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass.ifBlank { storePass }
            }
        }
    }

    buildTypes {
        release {
            // Never bake personal local.properties API credentials into release APKs.
            val releaseDefaultUserId = (System.getenv("R34_DEFAULT_USER_ID") ?: "").trim()
            val releaseDefaultApiKey = (System.getenv("R34_DEFAULT_API_KEY") ?: "").trim()
            buildConfigField("String", "DEFAULT_R34_USER_ID", "\"${escapeBuildConfig(releaseDefaultUserId)}\"")
            buildConfigField("String", "DEFAULT_R34_API_KEY", "\"${escapeBuildConfig(releaseDefaultApiKey)}\"")

            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val releaseSign = signingConfigs.findByName("release")
            // Never silently fall back to the debug keystore for release builds.
            if (releaseSign?.storeFile?.exists() == true) {
                signingConfig = releaseSign
            }
        }
        debug {
            val debugDefaultUserId = propOrEnv("r34.userId", "R34_DEFAULT_USER_ID")
            val debugDefaultApiKey = propOrEnv("r34.apiKey", "R34_DEFAULT_API_KEY")
            buildConfigField("String", "DEFAULT_R34_USER_ID", "\"${escapeBuildConfig(debugDefaultUserId)}\"")
            buildConfigField("String", "DEFAULT_R34_API_KEY", "\"${escapeBuildConfig(debugDefaultApiKey)}\"")

            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    sourceSets {
        // Expose Room schema JSONs to debug Robolectric unit tests (never bundled into release APKs)
        // and to androidTest instrumented migration tests.
        getByName("debug") {
            assets.srcDir("$projectDir/schemas")
        }
        getByName("androidTest") {
            assets.srcDir("$projectDir/schemas")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Fail release packaging loudly if no release keystore is configured, unless explicitly opted into
// an unsigned dry-run build via -PallowUnsignedRelease=true (e.g. fork PR verification in CI).
gradle.taskGraph.whenReady {
    val wantsReleasePackage = allTasks.any { task ->
        task.project == project && task.name in setOf(
            "assembleRelease",
            "bundleRelease",
            "packageRelease",
            "packageReleaseBundle"
        )
    }
    if (wantsReleasePackage) {
        val allowUnsigned = (findProperty("allowUnsignedRelease") as? String)
            ?.equals("true", ignoreCase = true) == true
        val hasReleaseKeystore = android.signingConfigs.findByName("release")?.storeFile?.exists() == true
        if (!hasReleaseKeystore && !allowUnsigned) {
            throw GradleException(
                "Release signing is not configured. Refusing to build a debug-signed or unsigned release APK. " +
                    "Configure signing.storeFile/signing.storePassword/signing.keyAlias in local.properties " +
                    "(or RELEASE_STORE_FILE/RELEASE_STORE_PASSWORD/RELEASE_KEY_ALIAS env vars), " +
                    "or pass -PallowUnsignedRelease=true for an explicit unsigned dry-run."
            )
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Jetpack Compose Material 3
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.8.5")

    // Coroutines & Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    // Networking
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Images & Animated GIF/WebP
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

    // Video Playback (Media3 ExoPlayer + HLS for Reddit audio)
    implementation("androidx.media3:media3-exoplayer:1.5.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.5.0")
    implementation("androidx.media3:media3-ui:1.5.0")
    implementation("androidx.media3:media3-datasource-okhttp:1.5.0")

    // Local Database (Room)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Settings (DataStore)
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Biometric lock (Samsung fingerprint / face unlock)
    implementation("androidx.biometric:biometric:1.1.0")

    // Unit & Robolectric integration testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("androidx.room:room-testing:2.6.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
