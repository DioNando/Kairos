plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.kairos.app"
    // compileSdk 37 requis par Compose 1.12.0-alpha03 (tiré par material3 1.5.0-alpha — M3 Expressive).
    compileSdk = 37

    defaultConfig {
        applicationId = "com.kairos.app"
        // Adaptive icons + Material You : minSdk 26 évite les bitmaps de secours.
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // R8 : retrait du code mort + obfuscation, et élagage des ressources inutilisées.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    // Authentification (empreinte / code de l'appareil) avant de modifier une clé API. biometric 1.1.0
    // tire un vieux fragment (1.2.x) incompatible avec l'API ActivityResult → fragment moderne forcé.
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.graphics.shapes)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)

    // Rappels d'échéance : planification différée résiliente au redémarrage.
    implementation(libs.androidx.work.runtime.ktx)

    // Widget écran d'accueil (matrice 2×2) via Glance (Compose pour App Widgets).
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)

    // Reformulation IA des notes (optionnelle) : HTTP + stockage chiffré de la clé API.
    implementation(libs.okhttp)
    implementation(libs.androidx.security.crypto)

    // Wear OS : pousse les compteurs de quadrants vers la montre (Data Layer) pour la tuile.
    implementation(libs.play.services.wearable)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)

    debugImplementation(libs.androidx.ui.tooling)
}
    testImplementation(libs.kotlinx.coroutines.test)
