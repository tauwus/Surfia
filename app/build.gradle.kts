import java.net.URI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// Firebase config comes from the Firebase console (see docs/SETUP.md). Until app/google-services.json
// exists the app still builds and runs in demo mode with sample data.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// URL of the Surfia Cloudflare Worker (worker/, docs/SETUP.md), from local.properties:
//   surfia.apiUrl=https://surfia-api.<account>.workers.dev
// Empty = no backend: classification uses the offline keyword filter.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val surfiaApiUrl: String = localProperties.getProperty("surfia.apiUrl").orEmpty().trim()

// Host of the links in Firebase Auth emails (Templates → action URL https://<host>/auth/action),
// opened in the app through Android App Links. Defaults to the Worker's host.
//   surfia.linkHost=api.surfia.my.id
val surfiaLinkHost: String = localProperties.getProperty("surfia.linkHost")?.trim()?.takeIf { it.isNotEmpty() }
    ?: surfiaApiUrl.takeIf { it.isNotEmpty() }?.let { URI(it).host }
    ?: "api.surfia.my.id"

android {
    namespace = "com.ayomancing.surfia"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.ayomancing.surfia"
        minSdk = 30
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SURFIA_API_URL", "\"$surfiaApiUrl\"")
        buildConfigField("String", "SURFIA_LINK_HOST", "\"$surfiaLinkHost\"")
        manifestPlaceholders["surfiaLinkHost"] = surfiaLinkHost
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            // Turns on the "Surfia Galeri" launcher (DevGalleryActivity) in debug builds only.
            manifestPlaceholders["devGalleryEnabled"] = "true"
        }
        release {
            manifestPlaceholders["devGalleryEnabled"] = "false"
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.webkit)
    // Local cache of the family data (data/local): screens read Room, Firestore syncs into it.
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}