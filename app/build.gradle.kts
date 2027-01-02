import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.serialization")
}

fun signingProperty(name: String): String? {
    System.getenv(name)?.takeIf { it.isNotBlank() }?.let { return it }
    val candidates = listOfNotNull(
        System.getenv("SUPERBOOK_SIGNING_PROPERTIES")?.takeIf { it.isNotBlank() },
        "/cursor/stores/self/artifacts/superbook-signing.properties",
        rootProject.file("superbook-signing.properties").absolutePath,
    )
    for (path in candidates) {
        val file = file(path)
        if (!file.isFile) continue
        val props = Properties()
        file.inputStream().use { props.load(it) }
        val mapped = when (name) {
            "SUPERBOOK_KEYSTORE" -> props.getProperty("storeFile")
            "SUPERBOOK_KEYSTORE_PASSWORD" -> props.getProperty("storePassword")
            "SUPERBOOK_KEY_ALIAS" -> props.getProperty("keyAlias")
            "SUPERBOOK_KEY_PASSWORD" -> props.getProperty("keyPassword")
            else -> null
        }
        if (!mapped.isNullOrBlank()) return mapped
    }
    return null
}

val stableStoreFile = signingProperty("SUPERBOOK_KEYSTORE")
val stableStorePassword = signingProperty("SUPERBOOK_KEYSTORE_PASSWORD")
val stableKeyAlias = signingProperty("SUPERBOOK_KEY_ALIAS") ?: "superbook"
val stableKeyPassword = signingProperty("SUPERBOOK_KEY_PASSWORD") ?: stableStorePassword
val hasStableSigning = !stableStoreFile.isNullOrBlank() &&
    file(stableStoreFile).isFile &&
    !stableStorePassword.isNullOrBlank() &&
    !stableKeyPassword.isNullOrBlank()

android {
    namespace = "app.superbook.notes"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.superbook.notes"
        minSdk = 26
        targetSdk = 36
        versionCode = 69
        versionName = "1.68.0"
        buildConfigField("String", "SUPABASE_URL", "\"https://xsvfkuwlmrarneezkmmj.supabase.co\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"sb_publishable_gLu0wSs9EWGgczimvbb3jQ_8-4ikwkS\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (hasStableSigning) {
            create("stable") {
                storeFile = file(stableStoreFile!!)
                storePassword = stableStorePassword
                keyAlias = stableKeyAlias
                keyPassword = stableKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasStableSigning) {
                signingConfig = signingConfigs.getByName("stable")
            }
        }
        debug {
            applicationIdSuffix = ""
            isDebuggable = true
            if (hasStableSigning) {
                signingConfig = signingConfigs.getByName("stable")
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
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = true
    }
}

gradle.taskGraph.whenReady {
    val needsApk = allTasks.any { task ->
        task.name.startsWith("assemble") || task.name.startsWith("bundle") || task.name.contains("package")
    }
    if (needsApk && !hasStableSigning) {
        throw GradleException(
            "Stable Superbook signing key is missing. Reuse the existing keystore; do not generate a new debug key. " +
                "Set SUPERBOOK_KEYSTORE, SUPERBOOK_KEYSTORE_PASSWORD, SUPERBOOK_KEY_ALIAS and SUPERBOOK_KEY_PASSWORD, " +
                "or provide SUPERBOOK_SIGNING_PROPERTIES pointing at the private signing properties file.",
        )
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlin:kotlin-stdlib:2.0.21")

    implementation("androidx.datastore:datastore-preferences:1.1.2")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("androidx.biometric:biometric:1.1.0")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")

    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.zxing:core:3.5.3")

    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.room:room-testing:2.6.1")
    testImplementation("com.google.truth:truth:1.4.4")
}
