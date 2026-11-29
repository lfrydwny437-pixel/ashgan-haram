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

    // Reuse the already-reviewed repository datasets; no second Quran/adhkar copy.
    sourceSets.getByName("main").assets.srcDir(file("../../assets/islamic"))
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.ktx)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)

    // Mapsforge renderer only. Actual .map data packs are separate assets.
    implementation(libs.mapsforge.map.android)
    implementation(libs.mapsforge.map)
}
