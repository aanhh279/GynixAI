plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "app.gynix"
    compileSdk = 34
    defaultConfig {
        applicationId = "app.gynix"
        minSdk = 26
        targetSdk = 34
        versionCode = 21
        versionName = "3.18"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    // KHÓA KÝ CỐ ĐỊNH (bắt buộc để cập nhật đè được): CI giải mã keystore từ GitHub Secrets rồi truyền qua biến môi trường.
    // Không có biến → vẫn build bằng khóa debug mặc định (mỗi lần build một khóa khác → KHÔNG cài đè được bản cũ).
    signingConfigs {
        create("gynix") {
            val ks = System.getenv("GYNIX_KEYSTORE")
            if (!ks.isNullOrEmpty() && file(ks).exists()) {
                storeFile = file(ks)
                storePassword = System.getenv("GYNIX_KS_PASS")
                keyAlias = System.getenv("GYNIX_KEY_ALIAS").takeUnless { it.isNullOrEmpty() } ?: "gynix"
                keyPassword = System.getenv("GYNIX_KEY_PASS").takeUnless { it.isNullOrEmpty() } ?: System.getenv("GYNIX_KS_PASS")
            }
        }
    }
    buildTypes {
        debug { if (!System.getenv("GYNIX_KEYSTORE").isNullOrEmpty()) signingConfig = signingConfigs.getByName("gynix") }
        release { isMinifyEnabled = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
