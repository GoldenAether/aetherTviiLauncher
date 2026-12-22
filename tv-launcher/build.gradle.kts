plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.aether.materialyoutv"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.aether.materialyoutv"
        minSdk = 28
        targetSdk = 35
        versionCode = 12
        versionName = "0.12"
        for (k in listOf("GOOGLE_CLIENT_ID", "GOOGLE_CLIENT_SECRET"))
            buildConfigField("String", k, "\"${System.getenv(k).orEmpty().ifEmpty { if (k == "GOOGLE_CLIENT_ID") "332847940444-t13b9vkjbqvuavvnq18h7j96iapp6v5t.apps.googleusercontent.com" else "" }}\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
}
