plugins {
    id("com.android.application")
}

android {
    namespace = "com.example.metarmap"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.metarmap"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("org.osmdroid:osmdroid-android:6.1.20")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20260814") // Android's org.json is stubbed in unit tests
}
