plugins {
    alias(libs.plugins.android.application)
}

// Plugin Google Services hanya dipasang jika file google-services.json sudah ada,
// supaya project tetap bisa di-build sebelum Firebase disiapkan.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

android {
    namespace = "com.swu.bizmindai"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.swu.bizmindai"
        minSdk = 24
        targetSdk = 34
        versionCode = 3
        versionName = "3.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // =====================================================================
        // GANTI dengan email developer (pembuat aplikasi).
        // Email ini menerima permintaan langganan & satu-satunya akun
        // yang bisa membuka halaman Admin untuk membuat kode aktivasi.
        // Wajib sama dengan email di file firestore.rules.
        // =====================================================================
        buildConfigField("String", "DEVELOPER_EMAIL", "\"asharadittama26@gmail.com\"")
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)

    // Penyimpanan lokal terenkripsi (Gemini API key, pengaturan)
    implementation(libs.security.crypto)

    // Firebase Auth + Firestore + Google Sign-In
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.play.services.auth)

    // OpenRouter AI & Barcode Scanner (POS Multi-Barcode)
    implementation(libs.okhttp)
    implementation(libs.gson)
    implementation(libs.zxing.embedded)

    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
