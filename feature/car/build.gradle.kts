plugins { id("com.android.library") }

android {
    namespace = "com.example.expressivecalculator.feature.car"
    compileSdk = 37
    compileSdkMinor = 2
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:prefs"))
    implementation("androidx.car.app:app:1.9.0-alpha03")
    implementation("androidx.car.app:app-projected:1.9.0-alpha03")
}