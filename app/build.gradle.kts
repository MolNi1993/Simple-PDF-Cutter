import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun loadProps(path: String): Properties = Properties().apply {
    val f = rootProject.file(path)
    if (f.exists()) f.inputStream().use { load(it) }
}

// Signatur der Release-Ausgabe: signing/release-signing.properties
// (storeFile, storePassword, keyAlias, keyPassword) oder Umgebungsvariablen
// PDFCUTTER_KEYSTORE / PDFCUTTER_STORE_PASS / PDFCUTTER_KEY_ALIAS / PDFCUTTER_KEY_PASS.
// Fehlt beides, entsteht eine unsignierte Release-APK.
val releaseSigning = loadProps("signing/release-signing.properties")
fun releaseValue(key: String, env: String): String? = System.getenv(env) ?: releaseSigning.getProperty(key)


android {
    namespace = "app.pdfcutter"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.pdfcutter"
        minSdk = 30
        targetSdk = 35
        versionCode = 3
        versionName = "3.0"
        resValue("string", "app_name", "PDF Cutter")
        // Sprache beim allerersten Start und ob dann ein Sprachwahl-Bildschirm erscheint
        buildConfigField("String", "DEFAULT_LANGUAGE", "\"en\"")
        buildConfigField("boolean", "ASK_LANGUAGE_ON_FIRST_START", "true")
    }

    signingConfigs {
        val store = releaseValue("storeFile", "PDFCUTTER_KEYSTORE")
        if (store != null) {
            create("release") {
                storeFile = rootProject.file(store)
                storePassword = releaseValue("storePassword", "PDFCUTTER_STORE_PASS")
                keyAlias = releaseValue("keyAlias", "PDFCUTTER_KEY_ALIAS")
                keyPassword = releaseValue("keyPassword", "PDFCUTTER_KEY_PASS") ?: storePassword
                storeType = "PKCS12"
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    flavorDimensions += "edition"
    productFlavors {
        create("github") {
            dimension = "edition"
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
                "META-INF/DEPENDENCIES",
                "META-INF/*.kotlin_module",
            )
            pickFirsts += setOf("META-INF/LICENSE*", "META-INF/NOTICE*")
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // PDF-Struktur lesen/schreiben (Apache License 2.0), vollständig in der APK enthalten
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
