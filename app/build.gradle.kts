plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.0.21"
}

android {
    namespace = "com.example.mark_03"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.example.mark_03.tracking"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0-tracking"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions { jvmTarget = "11" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.10.1")
    implementation("androidx.activity:activity:1.8.0")
    implementation("androidx.camera:camera-camera2:1.3.0")
    implementation("androidx.camera:camera-lifecycle:1.3.0")
    implementation("com.google.mlkit:face-detection:16.1.6")
}
