import java.text.SimpleDateFormat
import java.util.Date
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

// Firebase (đăng nhập / hồ sơ người dùng): chỉ bật plugin khi đã có app/google-services.json,
// để chưa có file cấu hình thì app vẫn build được (màn tài khoản sẽ báo "chưa cấu hình Firebase").
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
    // Crashlytics cần plugin này để sinh build ID, thiếu là app crash ngay lúc mở
    apply(plugin = "com.google.firebase.crashlytics")
}

// Giống ST001/ST002: đọc versionCode, versionName và thông tin ký app từ keystore.properties ở thư mục gốc.
// Mẫu: keystore.properties.example. File thật chứa mật khẩu nên KHÔNG đưa lên git.
val signingProperties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasReleaseSigning = listOf("storeFile", "storePassword", "alias", "keyPassword")
    .all { !signingProperties.getProperty(it).isNullOrBlank() }
val releaseVersionCode = (signingProperties.getProperty("versionCode") ?: "10").trim().toInt()
val releaseVersionName = (signingProperties.getProperty("versionName") ?: "1.0.1").trim()

android {
    namespace = "com.tqascend.sunnysillyworld.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.tqascend.sunnysillyworld.app"
        minSdk = 24
        targetSdk = 36
        versionCode = releaseVersionCode
        versionName = releaseVersionName
    }
    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = rootProject.file(signingProperties.getProperty("storeFile"))
                storePassword = signingProperties.getProperty("storePassword")
                keyAlias = signingProperties.getProperty("alias")
                keyPassword = signingProperties.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Có keystore.properties đầy đủ thì ký bằng keystore thật, chưa có thì tạm ký bằng khoá debug (giống ST001)
            signingConfig = if (hasReleaseSigning) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }
    bundle {
        // KHÔNG tách theo ngôn ngữ: app đổi ngôn ngữ ngay trong app, nếu tách thì bản cài từ Play
        // chỉ có ngôn ngữ của máy và đổi sang ngôn ngữ khác sẽ không có chữ.
        language { enableSplit = false }
        density { enableSplit = true }
        abi { enableSplit = true }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions { jvmTarget = "11" }
    buildFeatures { compose = true }
}

// Đặt tên file APK/AAB theo tên app, phiên bản và ngày build, giống ST001:
// ví dụ Fun_Play_Kids_v1.0.0_12.22.2026-release.apk / .aab
base {
    val formattedDate = SimpleDateFormat("MM.dd.yyyy").format(Date())
    archivesName.set("Sunny_Silly_World_v${android.defaultConfig.versionName}_$formattedDate")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")
    implementation("com.google.dagger:hilt-android:2.56")
    ksp("com.google.dagger:hilt-android-compiler:2.56")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // Firebase: đăng nhập email/mật khẩu + hồ sơ người dùng + điểm/bảng xếp hạng
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation ("com.google.firebase:firebase-crashlytics")
    implementation ("com.google.firebase:firebase-messaging")
    implementation ("com.google.firebase:firebase-config")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-functions")
    implementation("com.google.firebase:firebase-database")   // Realtime Database: dùng được gói Free (Spark)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    // Đăng nhập Google (Credential Manager + Sign in with Google → Firebase Auth)
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    implementation("androidx.work:work-runtime-ktx:2.10.0")   // ép bản WorkManager đã có (Ads SDK kéo theo)
    // Ads (giống ST002)
    implementation("com.github.lehongquyme:Adsmod:1.3.4")
    implementation("com.google.android.gms:play-services-ads:24.8.0")
    implementation("com.google.ads.mediation:facebook:6.21.0.0")
    implementation("com.google.ads.mediation:applovin:13.5.1.0")
    implementation("com.google.ads.mediation:ironsource:9.1.0.0")
    implementation("com.google.ads.mediation:unity:4.16.4.0")
    implementation("com.google.ads.mediation:mintegral:17.0.31.0")
    implementation("com.google.ads.mediation:pangle:7.7.0.2.0")
}
