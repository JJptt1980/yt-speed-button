plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.jjptt.ytspeed"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jjptt.ytspeed"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
}
