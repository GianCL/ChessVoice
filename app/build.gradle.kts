import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val externalKeystorePropsFile = file("${System.getProperty("user.home")}/.chessvoice-keys/keystore.properties")
val releaseSigningProps = Properties().apply {
    if (externalKeystorePropsFile.exists()) {
        externalKeystorePropsFile.inputStream().use { load(it) }
    }
}

val localPropsFile = rootProject.file("local.properties")
val localProps = Properties().apply {
    if (localPropsFile.exists()) {
        localPropsFile.inputStream().use { load(it) }
    }
}
val googleWebClientId = (localProps.getProperty("GOOGLE_WEB_CLIENT_ID")
    ?: System.getenv("GOOGLE_WEB_CLIENT_ID")
    ?: "").trim()
val escapedGoogleWebClientId = googleWebClientId.replace("\\", "\\\\").replace("\"", "\\\"")

val overrideVersionCode = (project.findProperty("chessvoiceVersionCode") as String?)?.toIntOrNull()
val overrideVersionName = (project.findProperty("chessvoiceVersionName") as String?)?.trim()?.takeIf { it.isNotEmpty() }
val enableOtbCameraLab = (project.findProperty("enableOtbCameraLab") as String?)?.toBooleanStrictOrNull() ?: true

android {
    namespace = "com.chessvoice.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.chessvoice.app"
        minSdk = 26
        targetSdk = 37
        versionCode = overrideVersionCode ?: 67
        versionName = overrideVersionName ?: "1.4"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$escapedGoogleWebClientId\"")
        buildConfigField("boolean", "ENABLE_OTB_CAMERA_LAB", enableOtbCameraLab.toString())
    }

    signingConfigs {
        // Keystore de depuración local exclusivo para Chess Voice
        val cvDebugStore = file("${System.getProperty("user.home")}/.android/chessvoice-debug.keystore")
        create("chessvoiceDebug") {
            storeFile = cvDebugStore
            storePassword = "chessvoice"
            keyAlias = "chessvoicedebug"
            keyPassword = "chessvoice"
        }

        // Firma estable y exclusiva de distribución, cargada fuera del repositorio
        val releaseStorePath = releaseSigningProps.getProperty("storeFile")
            ?: System.getenv("CHESSVOICE_KEYSTORE_PATH")
        val releaseStorePass = releaseSigningProps.getProperty("storePassword")
            ?: System.getenv("CHESSVOICE_KEYSTORE_PASSWORD")
        val releaseKeyAlias = releaseSigningProps.getProperty("keyAlias")
            ?: System.getenv("CHESSVOICE_KEY_ALIAS")
        val releaseKeyPass = releaseSigningProps.getProperty("keyPassword")
            ?: System.getenv("CHESSVOICE_KEY_PASSWORD")

        if (!releaseStorePath.isNullOrBlank() &&
            !releaseStorePass.isNullOrBlank() &&
            !releaseKeyAlias.isNullOrBlank() &&
            !releaseKeyPass.isNullOrBlank() &&
            file(releaseStorePath).exists()
        ) {
            create("chessvoiceRelease") {
                storeFile = file(releaseStorePath)
                storePassword = releaseStorePass
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPass
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("chessvoiceDebug")
            ndk {
                // Opción C: x86_64 disponible en compilaciones de desarrollo y pruebas
                abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("chessvoiceRelease")
                ?: signingConfigs.getByName("chessvoiceDebug")
            ndk {
                // Opción C: APK oficial de distribución con ARM64 (16 KiB) y ARMv7
                abiFilters += listOf("arm64-v8a", "armeabi-v7a")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(project(":core-chess"))
    implementation(project(":core-engine"))
    implementation(project(":core-personalities"))
    implementation(project(":core-voice"))
    implementation(project(":core-data"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.identity.googleid)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    if (enableOtbCameraLab) {
        implementation(libs.google.ai.edge.litert)
    } else {
        compileOnly(libs.google.ai.edge.litert)
        testImplementation(libs.google.ai.edge.litert)
    }
    implementation("androidx.fragment:fragment:1.6.2")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation(files("libs/sherpa-onnx-static-link-onnxruntime-1.13.8.aar"))

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
