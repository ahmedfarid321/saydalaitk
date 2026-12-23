plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.af.pharmacy"
    compileSdk = 35
    defaultConfig { applicationId = "com.af.pharmacy"; minSdk = 26; targetSdk = 35; versionCode = 2; versionName = "2.0" }
    signingConfigs { getByName("debug") { storeFile = file("debug.p12"); storeType = "pkcs12"; storePassword = "android"; keyAlias = "af"; keyPassword = "android" } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
