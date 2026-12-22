plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.rainy.weather"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.rainy.weather"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
}
