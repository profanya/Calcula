plugins { id("com.android.library") }

android {
    namespace = "com.example.expressivecalculator.core.nativebridge"
    compileSdk = 37
    compileSdkMinor = 2
    defaultConfig { minSdk = 29 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    ndkVersion = "27.0.12077973"
}