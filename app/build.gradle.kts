import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.util.Base64

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.hillclimb.vxkrqp"
    minSdk = 24
    targetSdk = 36
    versionCode = 4
    versionName = "4.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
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
      isMinifyEnabled = false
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
  androidResources {
    noCompress += listOf("ogg", "wav")
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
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
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.IGNORE }

val rootDebugKeystoreFile = rootProject.layout.projectDirectory.file("debug.keystore").asFile
val rootDebugKeystoreBase64File = rootProject.layout.projectDirectory.file("debug.keystore.base64").asFile
val debugKeystoreBase64Env = providers.environmentVariable("DEBUG_KEYSTORE_BASE64")
val isCiEnv = providers.environmentVariable("CI")
val javaHomeDir = System.getProperty("java.home")

val ensureDebugKeystore by tasks.registering {
  val keystoreOut = rootDebugKeystoreFile
  val base64In = rootDebugKeystoreBase64File
  val base64EnvProvider = debugKeystoreBase64Env
  val ciEnvProvider = isCiEnv
  val keytoolExecutable = File(javaHomeDir, "bin/keytool").absolutePath
  onlyIf { !keystoreOut.exists() }
  doLast {
    if (!keystoreOut.exists()) {
      val envBase64 = base64EnvProvider.orNull?.trim().orEmpty()
      when {
        envBase64.isNotBlank() -> {
          val cleaned = envBase64.replace("\\s+".toRegex(), "")
          keystoreOut.writeBytes(Base64.getDecoder().decode(cleaned))
        }
        base64In.exists() -> {
          val cleaned = base64In.readText().replace("\\s+".toRegex(), "")
          keystoreOut.writeBytes(Base64.getDecoder().decode(cleaned))
        }
        ciEnvProvider.orNull.equals("true", ignoreCase = true) -> {
          throw org.gradle.api.GradleException(
            "Stable debug keystore missing in CI! Commit debug.keystore.base64 or set the DEBUG_KEYSTORE_BASE64 GitHub Secret so APK SHA-1 matches Firebase."
          )
        }
        else -> {
          val process = ProcessBuilder(
            keytoolExecutable,
            "-genkeypair",
            "-v",
            "-keystore", keystoreOut.absolutePath,
            "-storepass", "android",
            "-alias", "androiddebugkey",
            "-keypass", "android",
            "-keyalg", "RSA",
            "-keysize", "2048",
            "-validity", "10000",
            "-dname", "CN=Android Debug,O=Android,C=US"
          ).inheritIO().start()
          val exitCode = process.waitFor()
          if (exitCode != 0) {
            throw org.gradle.api.GradleException("Failed to generate debug.keystore (exit code $exitCode)")
          }
        }
      }
    }
  }
}

val appGoogleServicesFile = layout.projectDirectory.file("google-services.json").asFile
val googleServicesJsonEnv = providers.environmentVariable("GOOGLE_SERVICES_JSON")
val googleServicesJsonBase64Env = providers.environmentVariable("GOOGLE_SERVICES_JSON_BASE64")

val ensureGoogleServicesJson by tasks.registering {
  val targetFile = appGoogleServicesFile
  val rawJsonProvider = googleServicesJsonEnv
  val base64JsonProvider = googleServicesJsonBase64Env
  onlyIf { !targetFile.exists() }
  doLast {
    if (!targetFile.exists()) {
      val rawJson = rawJsonProvider.orNull
      val base64Json = base64JsonProvider.orNull
      when {
        !rawJson.isNullOrBlank() -> targetFile.writeText(rawJson)
        !base64Json.isNullOrBlank() -> {
          val cleaned = base64Json.replace("\\s+".toRegex(), "")
          targetFile.writeBytes(Base64.getDecoder().decode(cleaned))
        }
      }
    }
  }
}

tasks.configureEach {
  if (name == "validateSigningDebug") {
    dependsOn(ensureDebugKeystore)
  }
  if (name.endsWith("GoogleServices")) {
    dependsOn(ensureGoogleServicesJson)
  }
}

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
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  // implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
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
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
