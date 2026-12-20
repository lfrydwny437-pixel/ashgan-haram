import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.security.MessageDigest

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
        minSdk = 21  // Android 5.0+: every feature works or degrades gracefully (see DIAGNOSTIC_REPORT_FA.md)
        targetSdk = 35
        // CI passes VERSION_CODE (github.run_number + 100) so every pushed build is a strictly newer update.
        val vc = (System.getenv("VERSION_CODE") ?: project.findProperty("versionCodeOverride")?.toString())?.toIntOrNull() ?: 2
        versionCode = vc
        versionName = "1.15.$vc"
        multiDexEnabled = true  // native multidex on API 21+ (ART); no support library needed
        // Build channel shown in Settings → About and diagnostics.
        buildConfigField("String", "CHANNEL", "\"" + (System.getenv("BUILD_CHANNEL") ?: "local") + "\"")
        // Public, unauthenticated URL of the update manifest (update.json). Empty = auto-update not configured.
        // Set it with the repository variable UPDATE_MANIFEST_URL (see DIAGNOSTIC_REPORT_FA.md). Never put a token here.
        // Default: the stable "latest" release of this (public) repository. Overridable with UPDATE_MANIFEST_URL.
        val defaultManifest = "https://github.com/lfrydwny437-pixel/ashgan-haram/releases/download/latest/update.json"
        val manifestUrl = (System.getenv("UPDATE_MANIFEST_URL") ?: project.findProperty("updateManifestUrl")?.toString()).orEmpty().ifBlank { defaultManifest }
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"" + manifestUrl.replace("\"", "") + "\"")
        vectorDrawables { useSupportLibrary = true }
        // UI languages: Persian (default), Arabic, English. Drops the other locales AppCompat/Play libraries ship.
        @Suppress("DEPRECATION")
        resourceConfigurations += listOf("fa", "ar", "en")
    }

    signingConfigs {
        // Shared, NON-SECRET debug key (password "android"): local debug builds only.
        getByName("debug") {
            storeFile = file("debug-shared.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // PRIVATE release key. It never lives in the repository: CI decodes it from the GitHub Actions secret
        // RELEASE_KEYSTORE_BASE64 into a temp file and passes the path + passwords as environment variables.
        val ks = System.getenv("RELEASE_KEYSTORE_PATH")
        if (!ks.isNullOrBlank() && file(ks).exists()) {
            create("release") {
                storeFile = file(ks)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS") ?: "ashgan-release"
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD") ?: System.getenv("RELEASE_KEYSTORE_PASSWORD")
                enableV1Signing = true; enableV2Signing = true; enableV3Signing = true
            }
        }
    }
    val releaseSigning = signingConfigs.findByName("release")

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (releaseSigning != null) signingConfig = releaseSigning
        }
        // Release-like build for the public preview: R8 + resource shrinking, not debuggable. Signed with the private
        // release key when CI provides it; otherwise (local builds, or before the owner adds the secrets) with the debug key.
        create("preview") {
            initWith(getByName("release"))
            isDebuggable = false
            signingConfig = releaseSigning ?: signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
        }
    }

    // One universal APK (ARM only: armeabi-v7a + arm64-v8a) plus one smaller APK per ARM ABI; the in-app updater
    // downloads the split that matches the phone. All of them share one versionCode, so any of them updates any other
    // in place. x86/x86_64 (emulators, Intel tablets) are not built.
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a")
            isUniversalApk = true
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { compose = true; buildConfig = true }

    testOptions { unitTests.isReturnDefaultValues = true }

    // minSdk 21 guard: `./gradlew lintDebug` reports any call to an API newer than the phone supports.
    lint {
        checkOnly += setOf("NewApi", "InlinedApi", "ObsoleteSdkInt")
        abortOnError = false
        checkReleaseBuilds = false
    }

    androidResources {
        // The map package is copied to internal storage with byte-accurate progress.
        // The map is copied to internal storage with byte-accurate progress; the routing graph is memory-mapped
        // straight from the APK, so both must be stored uncompressed.
        noCompress += listOf("mbtiles", "bin")
    }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
        // No x86/x86_64 native code in any APK, the universal one included.
        jniLibs { excludes += setOf("lib/x86/**", "lib/x86_64/**") }
    }

    // Reuse the reviewed repository datasets; no second Quran/adhkar copy.
    sourceSets.getByName("main").assets.srcDir(file("../../assets/islamic"))
    sourceSets.getByName("main").assets.srcDir(file("../../assets/data"))
    // All-Iraq vector tiles, merged from <100 MB parts at build time (GitHub's per-file limit).
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/mapassets"))
}

val mergeIraqMap = tasks.register("mergeIraqMap") {
    val parts = fileTree("mapdata") { include("iraq-v2.mbtiles.part-*") }
    val shaFile = file("mapdata/iraq-v2.mbtiles.sha256")
    val outDir = layout.buildDirectory.dir("generated/mapassets")
    inputs.files(parts, shaFile)
    outputs.dir(outDir)
    doLast {
        val out = outDir.get().file("map/iraq-v2.mbtiles").asFile
        out.parentFile.mkdirs()
        val md = MessageDigest.getInstance("SHA-256")
        out.outputStream().use { o ->
            parts.files.sortedBy { it.name }.forEach { p ->
                p.inputStream().use { input ->
                    val buf = ByteArray(1 shl 20)
                    while (true) { val n = input.read(buf); if (n < 0) break; o.write(buf, 0, n); md.update(buf, 0, n) }
                }
            }
        }
        val got = md.digest().joinToString("") { "%02x".format(it) }
        val want = shaFile.readText().trim().split(" ").first()
        check(got == want) { "Iraq map parts are corrupt: sha256 $got != $want" }
    }
}
tasks.named("preBuild") { dependsOn(mergeIraqMap) }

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
    implementation(libs.androidx.appcompat)
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.mlkit.barcode)          // bundled model: QR scanning works fully offline
    implementation(libs.androidx.metrics.performance)

    implementation(libs.androidx.exifinterface)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
}
