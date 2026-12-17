import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "ir.ashganharam.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "ir.ashganharam.app"
        minSdk = 24
        targetSdk = 35
        // CI passes VERSION_CODE (github.run_number + 100) so every pushed build is a strictly newer update.
        val vc = (System.getenv("VERSION_CODE") ?: project.findProperty("versionCodeOverride")?.toString())?.toIntOrNull() ?: 2
        versionCode = vc
        versionName = "1.1.$vc-preview"
        // Public, unauthenticated URL of the update manifest (update.json). Empty = auto-update not configured.
        // Set it with the repository variable UPDATE_MANIFEST_URL (see DIAGNOSTIC_REPORT_FA.md). Never put a token here.
        val manifestUrl = System.getenv("UPDATE_MANIFEST_URL") ?: project.findProperty("updateManifestUrl")?.toString() ?: ""
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"" + manifestUrl.replace("\"", "") + "\"")
        vectorDrawables { useSupportLibrary = true }
        // Real phones only (keeps the APK ~27 MB smaller; x86 emulators are not packaged).
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        // Shared, NON-SECRET debug key (password "android") so that each CI preview
        // APK installs over the previous one. Never use it for a store release.
        getByName("debug") {
            storeFile = file("debug-shared.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Release-like build for the public preview: R8 + resource shrinking, not debuggable,
        // signed with the shared debug key so it installs over earlier previews.
        create("preview") {
            initWith(getByName("release"))
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true; buildConfig = true }

    testOptions { unitTests.isReturnDefaultValues = true }

    androidResources {
        // The map package is copied to internal storage with byte-accurate progress.
        noCompress += listOf("mbtiles")
    }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }

    // Reuse the reviewed repository datasets; no second Quran/adhkar copy.
    sourceSets.getByName("main").assets.srcDir(file("../../assets/islamic"))
    sourceSets.getByName("main").assets.srcDir(file("../../assets/data"))
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.maplibre.android)
    implementation(libs.play.services.nearby)
    implementation(libs.tink.android)
    implementation(libs.zxing.core)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
}
