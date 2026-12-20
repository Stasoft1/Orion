plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val defaultBaseUrl = providers.gradleProperty("ORION_BASE_URL")
    .orElse(providers.gradleProperty("GOLOS_BASE_URL"))
    .orElse("local://device")
    .get()
val signingFile = System.getenv("GOLOS_KEYSTORE_FILE")
    ?: System.getenv("ORION_KEYSTORE_FILE")

android {
    namespace = "app.golos.assistant"
    compileSdk = 35

    defaultConfig {
        // A separate install preserves records in older APKs signed by a lost sandbox certificate.
        applicationId = providers.gradleProperty("ORION_APPLICATION_ID").orElse("app.orion.mobile").get()
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "3.5.0"
        buildConfigField("String", "DEFAULT_BASE_URL", "\"$defaultBaseUrl\"")
    }

    signingConfigs {
        if (!signingFile.isNullOrBlank()) {
            create("golosRelease") {
                storeFile = file(signingFile)
                storePassword = System.getenv("ORION_KEYSTORE_PASSWORD")
                    ?: System.getenv("GOLOS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ORION_KEY_ALIAS") ?: System.getenv("GOLOS_KEY_ALIAS") ?: "orion"
                keyPassword = System.getenv("ORION_KEY_PASSWORD")
                    ?: System.getenv("GOLOS_KEY_PASSWORD")
                    ?: System.getenv("ORION_KEYSTORE_PASSWORD")
                    ?: System.getenv("GOLOS_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (!signingFile.isNullOrBlank()) signingConfig = signingConfigs.getByName("golosRelease")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
