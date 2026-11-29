plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
}

android {
    namespace = "ir.ashganharam.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "ir.ashganharam.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    // Reuse reviewed repository datasets; no second Quran/adhkar copy.
    sourceSets.getByName("main").assets.srcDir(file("../../assets/islamic"))
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.ktx)

    // Persistent offline storage and scheduled retry work.
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)

    // Camera and QR: CameraX + ML Kit barcode scanner.
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.google.mlkit.barcode)

    // Mapsforge renderer only; actual offline map files/route graph are separate data.
    implementation(libs.mapsforge.map.android)
    implementation(libs.mapsforge.map)

    // ZXing is catalogued as a fallback; do not package both QR engines by default.
    // implementation(libs.zxing.core)
}
