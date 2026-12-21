import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
}

val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun signingValue(vararg envNames: String, propName: String): String? =
    envNames.firstNotNullOfOrNull { System.getenv(it)?.takeIf(String::isNotBlank) }
        ?: keystoreProperties.getProperty(propName)?.takeIf(String::isNotBlank)

android {
    namespace = "com.melody.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.melody.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 15
        versionName = "1.0.13"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "GITHUB_REPO", "\"NafisImtiaz/Melody\"")
        ndk {
            // Intentional: targets arm64-v8a to keep bundled native libs (libdecent_usb_audio, taglib, ffmpeg) compact.
            abiFilters += "arm64-v8a"
        }
    }

    signingConfigs {
        val keystorePath = signingValue("MELODY_KEYSTORE_PATH", "KEYSTORE_FILE", propName = "storeFile")
        val keystorePassword = signingValue("MELODY_KEYSTORE_PASSWORD", "KEYSTORE_PASSWORD", propName = "storePassword")
        val releaseKeyAlias = signingValue("MELODY_KEY_ALIAS", "KEY_ALIAS", propName = "keyAlias")
        val releaseKeyPassword = signingValue("MELODY_KEY_PASSWORD", "KEY_PASSWORD", propName = "keyPassword")

        if (keystorePath != null && keystorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null) {
            create("release") {
                storeFile = rootProject.file(keystorePath)
                storePassword = keystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            val allowDebugFallbackForRelease = (findProperty("melody.allowDebugReleaseSigning") as? String)
                ?.equals("true", ignoreCase = true) == true
            signingConfig = signingConfigs.findByName("release")
                ?: if (allowDebugFallbackForRelease) signingConfigs.getByName("debug") else null
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-Xskip-metadata-version-check"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/*.version"
            excludes += "/META-INF/proguard/*"
            excludes += "/META-INF/versions/*/OSGI-INF/MANIFEST.MF"
            excludes += "DebugProbesKt.bin"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.common)
    implementation(libs.media3.ffmpeg.decoder)
    implementation(project(":decent-usb-audio-wrapper-media3"))

    implementation(libs.coil.compose)
    implementation(libs.taglib) {
        exclude(group = "org.jetbrains.kotlin")
    }
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.datastore.preferences)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    debugImplementation(libs.androidx.ui.tooling)
}
