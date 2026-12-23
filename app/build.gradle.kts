import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  val localProperties = Properties()
  runCatching {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) localFile.inputStream().use { localProperties.load(it) }
  }

  defaultConfig {
    applicationId = "com.aistudio.kurostream.mwxkqt"
    minSdk = 24
    targetSdk = 36
    versionCode = (System.getenv("VERSION_CODE") ?: findProperty("VERSION_CODE")?.toString())?.toIntOrNull() ?: 1
    versionName = System.getenv("VERSION_NAME") ?: findProperty("VERSION_NAME")?.toString() ?: "0.1"

    // Xtream credentials are only read from the developer's local.properties; CI
    // builds get empty strings, so no secret is ever shipped in a public APK.
    fun xtreamField(key: String): String {
        val raw = localProperties.getProperty(key).orEmpty().trim()
        return "\"${raw.replace("\\", "\\\\").replace("\"", "\\\"")}\""
    }
    buildConfigField("String", "XTREAM_URL", xtreamField("xtream.url"))
    buildConfigField("String", "XTREAM_USER", xtreamField("xtream.user"))
    buildConfigField("String", "XTREAM_PASSWORD", xtreamField("xtream.password"))

    // Opt-in for the experimental subrelease; credentials are never embedded here.
    val xpSubrelease = System.getenv("XP_SUBRELEASE")?.equals("true", ignoreCase = true) ?: false
    buildConfigField("boolean", "XP_SUBRELEASE", xpSubrelease.toString())

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  androidResources {
    // Keep only the locales the app actually ships; dependency resources are a large
    // part of APK size and resident memory on low-end devices.
    localeFilters += listOf("en", "es")
  }

  splits {
    abi {
      isEnable = true
      reset()
      include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
      isUniversalApk = true
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      // Environment variables win in CI; local.properties lets local builds use the
      // same release key so GitHub Release APKs remain update-compatible via OTA.
      val keystorePath = System.getenv("KEYSTORE_PATH")
        ?: localProperties.getProperty("signing.storeFile")
        ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD") ?: localProperties.getProperty("signing.storePassword")
      keyAlias = System.getenv("KEY_ALIAS") ?: localProperties.getProperty("signing.keyAlias") ?: "upload"
      keyPassword = System.getenv("KEY_PASSWORD") ?: localProperties.getProperty("signing.keyPassword")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = true
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  packaging {
    jniLibs {
      useLegacyPackaging = true
      pickFirsts += "lib/**/libc++_shared.so"
    }
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.tv.material)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.fragment.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.androidx.biometric)
  implementation(libs.androidx.security.crypto)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.common)
  implementation(variantOf(libs.mpvlib.standard) { artifactType("aar") })
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.jsoup)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

// Pin the release certificate that installed apps and the in-app updater trust.
// A different keystore would produce APKs that fail with INSTALL_FAILED_UPDATE_INCOMPATIBLE.
tasks.register("verifyReleaseSigningCertificate") {
  // Only plain values are captured so the task works with the configuration cache.
  val expectedCert = "ad73c0ebe4a44576e7ad69c96229e315ff421c839c0426ec51f0bdb684f95f70"
  val release = android.signingConfigs.getByName("release")
  val storeFile = release.storeFile
  val storePassword = release.storePassword
  val keyAlias = release.keyAlias ?: "upload"
  val keyPassword = release.keyPassword
  doLast {
    if (storeFile == null || !storeFile.isFile) {
      error("Release keystore not found: ${storeFile?.absolutePath}; see docs/release-signing.md")
    }
    require(!storePassword.isNullOrBlank()) {
      "Release store password is not configured; see docs/release-signing.md"
    }
    val keytool = File(
      System.getProperty("java.home"),
      "bin/keytool${if (System.getProperty("os.name").startsWith("Windows")) ".exe" else ""}"
    )
    val command = mutableListOf(
      keytool.absolutePath, "-list", "-v",
      "-keystore", storeFile.absolutePath,
      "-alias", keyAlias,
      "-storepass:env", "KS_STORE_PASS"
    )
    val process = ProcessBuilder(command).apply {
      environment()["KS_STORE_PASS"] = storePassword
      if (keyPassword != null) {
        command += listOf("-keypass:env", "KS_KEY_PASS")
        environment()["KS_KEY_PASS"] = keyPassword
      }
      redirectErrorStream(true)
    }.start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    check(process.waitFor() == 0) { "keytool failed: $output" }
    val cert = Regex("(?:SHA256|SHA-256):\\s*([0-9A-Fa-f:]{95})")
      .find(output)?.groupValues?.get(1)
      ?.replace(":", "")?.lowercase()
    check(cert == expectedCert) {
      "Release certificate $cert does not match $expectedCert; " +
        "the in-app updater would fail with INSTALL_FAILED_UPDATE_INCOMPATIBLE. " +
        "See docs/release-signing.md"
    }
  }
}

tasks.matching {
  (it.name.startsWith("assemble") || it.name.startsWith("bundle") || it.name.startsWith("package")) &&
    it.name.endsWith("Release")
}.configureEach { dependsOn("verifyReleaseSigningCertificate") }
