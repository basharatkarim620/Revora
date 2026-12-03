import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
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

  defaultConfig {
    applicationId = "com.aistudio.revora.tqrvsm"
    minSdk = 24
    targetSdk = 36
    versionCode = 15
    versionName = "1.2.6"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePropertiesFile = rootProject.file("keystore.properties")
      if (keystorePropertiesFile.exists()) {
        val localProps = Properties().apply {
          keystorePropertiesFile.inputStream().use { load(it) }
        }
        val rawStoreFile = localProps.getProperty("storeFile")?.trim().orEmpty()
        val rawKeyAlias = localProps.getProperty("keyAlias")?.trim().orEmpty()
        val rawStorePassword = localProps.getProperty("storePassword")?.trim().orEmpty()
        val rawKeyPassword = localProps.getProperty("keyPassword")?.trim().orEmpty()

        fun isPlaceholder(value: String): Boolean =
          value.isBlank() || value.startsWith("YOUR_") || value == "CHANGE_ME"

        val hasStorePass = !isPlaceholder(rawStorePassword)
        val hasKeyPass = !isPlaceholder(rawKeyPassword)
        if (hasStorePass xor hasKeyPass) {
          throw org.gradle.api.GradleException(
            "Incomplete keystore.properties: both storePassword and keyPassword must be set."
          )
        }

        val resolvedStorePath = if (isPlaceholder(rawStoreFile)) {
          "C:/RevoraSigning/revora-release.jks"
        } else {
          rawStoreFile
        }
        val resolvedAlias = if (isPlaceholder(rawKeyAlias)) "revora" else rawKeyAlias

        storeFile = file(resolvedStorePath)
        keyAlias = resolvedAlias
        if (hasStorePass && hasKeyPass) {
          storePassword = rawStorePassword
          keyPassword = rawKeyPassword
        }
      } else {
        val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
        storeFile = file(keystorePath)
        storePassword = System.getenv("STORE_PASSWORD")
        keyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "upload"
        keyPassword = System.getenv("KEY_PASSWORD")
      }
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
      isCrunchPngs = false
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
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.systemProperty("robolectric.offline", "true")
        it.systemProperty("robolectric.dependency.dir", "/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7")
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
  ignoreList.add("STORE_PASSWORD")
  ignoreList.add("KEY_PASSWORD")
  ignoreList.add("KEY_ALIAS")
  ignoreList.add("KEYSTORE_PATH")
}

androidComponents {
  onVariants { variant ->
    fun parseEnvFile(file: File): Map<String, String> {
      if (!file.exists()) return emptyMap()
      return file.readLines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains("=") }
        .associate { line ->
          val key = line.substringBefore("=").trim()
          val value = line.substringAfter("=").trim().removeSurrounding("\"").removeSurrounding("'").trim()
          key to value
        }
    }

    fun isPlaceholderValue(v: String?): Boolean {
      val s = v?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")?.trim().orEmpty()
      return s.isEmpty() ||
        s.contains("your-project.supabase.co", ignoreCase = true) ||
        s.contains("placeholder.supabase.co", ignoreCase = true) ||
        s.contains("your-anon-key", ignoreCase = true) ||
        s.contains("placeholder-anon-key", ignoreCase = true) ||
        s.contains("your-google-web-client-id", ignoreCase = true) ||
        s.contains("placeholder-google-web-client-id", ignoreCase = true)
    }

    val secretsCacheFile = rootProject.file(".gradle/secrets-cache.properties")
    val dotEnvProps = parseEnvFile(rootProject.file(".env"))
    val cachedProps = parseEnvFile(secretsCacheFile).toMutableMap()
    val defaultEnvProps = parseEnvFile(rootProject.file(".env.example"))

    var cacheUpdated = false
    for (secretKey in listOf("SUPABASE_URL", "SUPABASE_ANON_KEY", "GOOGLE_WEB_CLIENT_ID")) {
      val liveVal = listOf(
        providers.environmentVariable(secretKey).orNull,
        dotEnvProps[secretKey],
        providers.gradleProperty(secretKey).orNull
      )
        .mapNotNull { it?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")?.trim() }
        .firstOrNull { !isPlaceholderValue(it) }

      if (liveVal != null && cachedProps[secretKey] != liveVal) {
        cachedProps[secretKey] = liveVal
        cacheUpdated = true
      }
    }

    if (cacheUpdated) {
      secretsCacheFile.parentFile?.mkdirs()
      val content = cachedProps.entries.joinToString("\n") { (k, v) -> "$k=$v" }
      secretsCacheFile.writeText(content + "\n")
    }

    fun resolveConfigValue(key: String, fallback: String): String {
      val candidates = listOf(
        providers.environmentVariable(key).orNull,
        dotEnvProps[key],
        cachedProps[key],
        providers.gradleProperty(key).orNull,
        defaultEnvProps[key],
        fallback
      )
      return candidates
        .mapNotNull { it?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")?.trim() }
        .firstOrNull { !isPlaceholderValue(it) }
        ?: fallback
    }

    fun obfuscateForBuildConfig(plain: String): String {
      if (plain.isEmpty() || isPlaceholderValue(plain)) return plain
      val mask = intArrayOf(0x52, 0x45, 0x56, 0x4F, 0x52, 0x41, 0x32, 0x36)
      val bytes = plain.encodeToByteArray()
      val hex = buildString(bytes.size * 2) {
        for (i in bytes.indices) {
          val b = (bytes[i].toInt() and 0xFF) xor mask[i % mask.size]
          append(b.toString(16).padStart(2, '0'))
        }
      }
      return "enc:v1:$hex"
    }

    val resolvedUrl = obfuscateForBuildConfig(
      resolveConfigValue("SUPABASE_URL", "https://placeholder.supabase.co")
    )
    val resolvedAnonKey = obfuscateForBuildConfig(
      resolveConfigValue("SUPABASE_ANON_KEY", "placeholder-anon-key")
    )
    val resolvedGoogleWebClientId = obfuscateForBuildConfig(
      resolveConfigValue("GOOGLE_WEB_CLIENT_ID", "your-google-web-client-id.apps.googleusercontent.com")
    )

    variant.buildConfigFields?.put(
      "SUPABASE_URL",
      com.android.build.api.variant.BuildConfigField(
        "String",
        "\"$resolvedUrl\"",
        "Supabase Public Project URL (encoded)"
      )
    )
    variant.buildConfigFields?.put(
      "SUPABASE_ANON_KEY",
      com.android.build.api.variant.BuildConfigField(
        "String",
        "\"$resolvedAnonKey\"",
        "Supabase Public Publishable Key (encoded)"
      )
    )
    variant.buildConfigFields?.put(
      "GOOGLE_WEB_CLIENT_ID",
      com.android.build.api.variant.BuildConfigField(
        "String",
        "\"$resolvedGoogleWebClientId\"",
        "Google OAuth 2.0 Web Client ID (encoded)"
      )
    )
  }
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.firebase.messaging)
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // Uncomment to use Firestore:
  // implementation(libs.firebase.firestore)

  // Credential Manager & Google Identity for Supabase Google Sign-In (Registration only)
  // implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)

  // Supabase Kotlin SDK & Ktor Engine
  implementation(platform(libs.supabase.bom))
  implementation(libs.supabase.postgrest)
  implementation(libs.supabase.auth)
  implementation(libs.supabase.realtime)
  implementation(libs.supabase.storage)
  implementation(libs.ktor.client.okhttp)
  implementation(libs.kotlinx.serialization.json)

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
  "ksp"(libs.moshi.kotlin.codegen)
}

tasks.register("exportRevoraReleaseArtifacts") {
  val releaseApkFile = layout.buildDirectory.file("outputs/apk/release/app-release.apk")
  val releaseAabFile = layout.buildDirectory.file("outputs/bundle/release/app-release.aab")
  val rootDirFile = rootProject.layout.projectDirectory.asFile
  doLast {
    val releaseApk = releaseApkFile.get().asFile
    val releaseAab = releaseAabFile.get().asFile
    val appVersionsDir = File(rootDirFile, "App versions")
    appVersionsDir.mkdirs()

    if (releaseApk.exists()) {
      releaseApk.copyTo(File(appVersionsDir, "Revora-v1.2.6-release.apk"), overwrite = true)
    }
    if (releaseAab.exists()) {
      releaseAab.copyTo(File(appVersionsDir, "Revora-v1.2.6-release.aab"), overwrite = true)
    }
  }
}

tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
  finalizedBy("exportRevoraReleaseArtifacts")
}



