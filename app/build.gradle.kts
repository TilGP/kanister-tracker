plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "de.tilgp.kanistertracker"
    compileSdk = 35
    defaultConfig {
        applicationId = "de.tilgp.kanistertracker"
        minSdk = 28
        targetSdk = 35
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1 // set by make: commit count
        versionName = findProperty("versionName") as String? ?: "1.0" // set by make: VERSION without leading v
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    testImplementation("junit:junit:4.13.2")
}
