import java.io.File
import java.net.URI
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Official Kazumi companion APK (unmodified, verified by pinned SHA-256 & official signing cert)
val kazumiVersion = "2.5.0"
val kazumiVersionCode = 215002L
val kazumiPackageName = "com.predidit.kazumi"
val kazumiAssetFileName = "Kazumi_android_${kazumiVersion}.apk"
val kazumiDownloadUrl = "https://github.com/Predidit/Kazumi/releases/download/${kazumiVersion}/${kazumiAssetFileName}"
val kazumiExpectedSha256 = "786f9b6d67ce74e423ee8baf6a00991d735541874baf46ff223fe3995f63ea6f"
val kazumiOfficialCertSha256 = "f4633dcf19ca0ccac7e730c57124a7acca57ce52b87913f9620d6bb718551d98"
val bundleKazumiProp = (findProperty("bundleKazumi") as? String)?.toBooleanStrictOrNull() ?: true
val kazumiGeneratedAssetsDir = layout.buildDirectory.dir("generated/kazumiAssets")
val kazumiLocalCacheDir = rootProject.file(".kazumi_cache")

fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().buffered().use { input ->
        val buf = ByteArray(65536)
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            digest.update(buf, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

val prepareKazumiBundledAsset = tasks.register("prepareKazumiBundledAsset") {
    val outputDir = kazumiGeneratedAssetsDir
    outputs.dir(outputDir)
    inputs.property("bundleKazumi", bundleKazumiProp)
    inputs.property("kazumiVersion", kazumiVersion)
    inputs.property("kazumiExpectedSha256", kazumiExpectedSha256)

    doLast {
        val outRoot = outputDir.get().asFile
        val targetDir = File(outRoot, "kazumi")
        if (!bundleKazumiProp) {
            if (outRoot.exists()) outRoot.deleteRecursively()
            outRoot.mkdirs()
            logger.lifecycle("Kazumi bundling disabled (-PbundleKazumi=false): building Lite edition.")
            return@doLast
        }

        if (!kazumiLocalCacheDir.exists()) kazumiLocalCacheDir.mkdirs()
        val cachedApk = File(kazumiLocalCacheDir, kazumiAssetFileName)
        if (!cachedApk.exists() || sha256Hex(cachedApk) != kazumiExpectedSha256) {
            logger.lifecycle("Downloading official Kazumi $kazumiVersion APK from $kazumiDownloadUrl ...")
            val tmpFile = File(kazumiLocalCacheDir, "$kazumiAssetFileName.part")
            URI(kazumiDownloadUrl).toURL().openConnection().apply {
                connectTimeout = 20_000
                readTimeout = 180_000
                setRequestProperty("User-Agent", "LiteMusic-Gradle-Build")
            }.getInputStream().use { input ->
                tmpFile.outputStream().buffered().use { output ->
                    input.copyTo(output, bufferSize = 65536)
                }
            }
            val actualHash = sha256Hex(tmpFile)
            if (actualHash != kazumiExpectedSha256) {
                tmpFile.delete()
                throw GradleException(
                    "Kazumi APK SHA-256 mismatch! expected=$kazumiExpectedSha256 actual=$actualHash"
                )
            }
            if (cachedApk.exists()) cachedApk.delete()
            if (!tmpFile.renameTo(cachedApk)) {
                tmpFile.copyTo(cachedApk, overwrite = true)
                tmpFile.delete()
            }
        }

        val verifiedHash = sha256Hex(cachedApk)
        if (verifiedHash != kazumiExpectedSha256) {
            throw GradleException(
                "Cached Kazumi APK SHA-256 mismatch! expected=$kazumiExpectedSha256 actual=$verifiedHash"
            )
        }

        targetDir.mkdirs()
        val bundledApk = File(targetDir, kazumiAssetFileName)
        if (!bundledApk.exists() || bundledApk.length() != cachedApk.length() || sha256Hex(bundledApk) != kazumiExpectedSha256) {
            cachedApk.copyTo(bundledApk, overwrite = true)
        }
        logger.lifecycle("Verified official Kazumi $kazumiVersion APK ready for Full edition (${bundledApk.length()} bytes).")
    }
}

android {
    namespace = "com.bilipure.music"
    compileSdk = 36

    defaultConfig {
        val accountUrl = providers.gradleProperty("mikuAccountUrl").orNull.orEmpty()
        require(accountUrl.isEmpty() || accountUrl.matches(Regex("https://[A-Za-z0-9.-]+(/[A-Za-z0-9_-]+)*")))
        buildConfigField("String", "MIKU_ACCOUNT_URL", "\"$accountUrl\"")
        applicationId = "com.bilipure.music"
        minSdk = 26
        targetSdk = 36
        versionCode = 7
        versionName = "1.6.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        resourceConfigurations += listOf("zh", "zh-rCN", "en")
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("boolean", "KAZUMI_BUNDLED", bundleKazumiProp.toString())
        buildConfigField("String", "KAZUMI_PACKAGE_NAME", "\"$kazumiPackageName\"")
        buildConfigField("String", "KAZUMI_BUNDLED_VERSION", "\"$kazumiVersion\"")
        buildConfigField("long", "KAZUMI_BUNDLED_VERSION_CODE", "${kazumiVersionCode}L")
        buildConfigField("String", "KAZUMI_ASSET_PATH", "\"kazumi/$kazumiAssetFileName\"")
        buildConfigField("String", "KAZUMI_BUNDLED_SHA256", "\"$kazumiExpectedSha256\"")
        buildConfigField("String", "KAZUMI_OFFICIAL_CERT_SHA256", "\"$kazumiOfficialCertSha256\"")
    }

    sourceSets {
        getByName("main") {
            assets.directories.add(kazumiGeneratedAssetsDir.get().asFile.absolutePath)
        }
    }

    androidResources {
        noCompress += listOf("apk")
    }

    // CI decodes KEYSTORE_BASE64 outside the checkout. Local builds can use a file directly.
    val signingValues = listOf("KEYSTORE_PATH", "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
        .associateWith { providers.environmentVariable(it).orNull }
    val releaseKey = if (signingValues.values.all { it == null }) {
        require(System.getenv("REQUIRE_RELEASE_SIGNING") != "true") { "Release signing is required" }
        signingConfigs.getByName("debug")
    } else {
        require(signingValues.values.none { it.isNullOrBlank() }) { "Incomplete release signing configuration" }
        signingConfigs.create("production") {
            storeFile = file(requireNotNull(signingValues["KEYSTORE_PATH"]))
            storePassword = signingValues["KEYSTORE_PASSWORD"]
            keyAlias = signingValues["KEY_ALIAS"]
            keyPassword = signingValues["KEY_PASSWORD"]
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = releaseKey
            buildConfigField("boolean", "IN_APP_UPDATE_ENABLED", "true")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        // Full R8 + non-debuggable Release optimization keeping the same appId to preserve login/data in place
        create("optimized") {
            initWith(getByName("release"))
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-opt"
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("boolean", "IN_APP_UPDATE_ENABLED", "false")
            matchingFallbacks += listOf("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-dev"
            buildConfigField("boolean", "IN_APP_UPDATE_ENABLED", "false")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        jniLibs {
            // Compress large native libraries (e.g. GeckoView libxul.so) in APK without stripping any binaries
            useLegacyPackaging = true
        }
        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/androidx/**",
                "/META-INF/com.android.tools/**",
                "/META-INF/*.kotlin_module",
                "/META-INF/*.version",
                "/META-INF/versions/**",
                "**/LICENSE.txt",
                "**/NOTICE",
                "DebugProbesKt.bin",
                "kotlin/**",
                "kotlin-tooling-metadata.json",
            )
        }
    }
}

composeCompiler {
    includeSourceInformation = false
    includeTraceMarkers = false
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.03.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.activity:activity-compose:1.10.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Media3 ExoPlayer + HLS Live + MediaSession + OkHttp DataSource
    val media3Version = "1.6.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-session:$media3Version")
    implementation("androidx.media3:media3-datasource-okhttp:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")

    // Lightweight Brotli decoder (MIT/BSD) for Bilibili Live WebSocket danmaku protover=3 frames
    implementation("org.brotli:dec:0.1.2")

    // Networking & Serialization
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jsoup:jsoup:1.18.3")
    implementation("androidx.browser:browser:1.8.0")
    // Dedicated Twitch live player WebView profile isolation (NOT used by general browser or Zhihu)
    implementation("androidx.webkit:webkit:1.12.1")
    // Official Mozilla GeckoView 150 stable (arm64-v8a, Kotlin 2.3.20, zero Media3 conflict, MPL-2.0)
    implementation("org.mozilla.geckoview:geckoview-arm64-v8a:150.0.20260511200624")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.10.2")

    // Image loading & Cover Palette Extraction
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")

    // QR Code generation for Bilibili Passport Login
    implementation("com.google.zxing:core:3.5.3")

    // Persistent Battery-Friendly Background Content Reserve Preloading
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    implementation("androidx.documentfile:documentfile:1.0.1")

    // Unit Testing (includes Robolectric for real Android SQLite V4->V5 migration & query latency tests)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.robolectric:robolectric:4.14.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

tasks.matching {
    it.name == "preBuild" ||
        (it.name.startsWith("merge") && it.name.endsWith("Assets")) ||
        it.name.contains("Lint", ignoreCase = true)
}.configureEach {
    dependsOn(prepareKazumiBundledAsset)
}
