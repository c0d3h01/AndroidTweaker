import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.hilt)
  alias(libs.plugins.room)
}

val localProps = Properties().apply {
  rootProject.file("signing/release.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
  rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}
val releaseKey = localProps.getProperty("KEYSTORE_FILE")?.let { rootProject.file(it) }

android {
  namespace = "com.c0d3h01.androidtweaker"
  compileSdk {
    version = release(37) { minorApiLevel = 2 }
  }

  defaultConfig {
    applicationId = "com.c0d3h01.androidtweaker"
    minSdk = 26
    targetSdk = 36
    versionCode = 353
    versionName = "3.6.0"
    manifestPlaceholders["appLabel"] = "@string/app_name"
    // The updater reads releases from this GitHub repository.
    buildConfigField("String", "UPDATE_REPOSITORY", "\"c0d3h01/AndroidTweaker\"")
  }

  signingConfigs {
    if (releaseKey != null) {
      create("release") {
        storeFile = releaseKey
        storePassword = localProps.getProperty("KEYSTORE_PASSWORD")
        keyAlias = localProps.getProperty("KEY_ALIAS", "androidtweaker")
        keyPassword = localProps.getProperty("KEY_PASSWORD")
      }
    }
  }

  buildTypes {
    // Android updates an app only when the key stays the same, so every build uses the project key.
    // It is not in the repository: without it, debug and preview use the debug key of this computer.
    debug {
      signingConfig = signingConfigs.findByName("release") ?: signingConfig
    }
    release {
      signingConfig = signingConfigs.findByName("release")
      // scripts/baseline-profile.sh records with the original names; R8 translates them.
      val recording = providers.gradleProperty("recordProfile").isPresent
      isMinifyEnabled = !recording
      isShrinkResources = !recording
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
    // As fast as a release, but installs beside it: for trying a change on a phone.
    create("preview") {
      initWith(getByName("release"))
      applicationIdSuffix = ".preview"
      signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
      manifestPlaceholders["appLabel"] = "Tweaker Preview"
    }
  }

  // The app shows the tweak scripts that are built into the engine.
  sourceSets.getByName("main").assets.srcDir("../engine/scripts")

  packaging.jniLibs {
    // The engine is a program: Android must unpack it to run it.
    useLegacyPackaging = true
    keepDebugSymbols += "**/libtweaker.so"
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  lint {
    ignoreTestSources = true
    abortOnError = true
    warningsAsErrors = false
  }

  testOptions.unitTests {
    isReturnDefaultValues = true
    isIncludeAndroidResources = true
    all {
      it.systemProperty("robolectric.graphicsMode", "NATIVE")
      it.systemProperty("roborazzi.test.record", System.getProperty("roborazzi.test.record") ?: "true")
      it.maxHeapSize = "2g"
      // A failure on GitHub can then be read in its log, without the report.
      it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
      // The screenshots come back too when Gradle takes the test results from its cache.
      it.outputs.dir(layout.buildDirectory.dir("outputs/roborazzi"))
      // `-PquickTests` (make check) skips the Robolectric tests that render screens or load
      // other Android versions; each needs a few hundred MB of Android system images on first run.
      if (providers.gradleProperty("quickTests").isPresent) {
        it.exclude("**/screenshots/**", "**/SplashScreenTest*", "**/StateRecoveryTest*", "**/UpdateManagerTest*", "**/ApkVerifierTest*")
      }
      // README and docs images are only rendered on request (make docs-screenshots).
      if (!providers.gradleProperty("docsScreenshots").isPresent) {
        it.exclude("**/DocsScreenshotTest*")
      }
    }
  }
}

// In a file of its own, so that a new versionCode in this one doesn't make Gradle rebuild the engine.
apply(from = "../engine/build-engine.gradle.kts")

androidComponents.onVariants { variant ->
  variant.sources.jniLibs?.addGeneratedSourceDirectory(tasks.named("buildEngine")) { it.property("output") as DirectoryProperty }
}

kotlin {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_17)
    optIn.addAll(
      "androidx.compose.material3.ExperimentalMaterial3Api",
      "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
      "androidx.compose.animation.ExperimentalSharedTransitionApi",
      "androidx.compose.foundation.layout.ExperimentalLayoutApi",
    )
  }
}

room {
  schemaDirectory("$projectDir/schemas")
}

dependencies {
  implementation(project(":domain"))

  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.kotlinx.collections.immutable)

  implementation(libs.androidx.core)
  implementation(libs.androidx.splashscreen)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.service)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.datastore)
  implementation(libs.androidx.work.runtime)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)

  implementation(platform(libs.compose.bom))
  implementation(libs.compose.ui)
  implementation(libs.compose.ui.tooling.preview)
  debugImplementation(libs.compose.ui.tooling)
  implementation(libs.compose.foundation)
  implementation(libs.compose.animation)
  implementation(libs.compose.material3)

  implementation(libs.hilt.android)
  ksp(libs.hilt.compiler)
  implementation(libs.androidx.hilt.navigation.compose)

  implementation(libs.shizuku.api)
  implementation(libs.shizuku.provider)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(platform(libs.compose.bom))
  testImplementation(libs.compose.ui.test.junit4)
  debugImplementation(libs.compose.ui.test.manifest)
}

// Stages the signed release APK at app/release/androidtweaker.apk (make release).
val hasReleaseKey = releaseKey != null
tasks.register<Copy>("stageReleaseApk") {
  // Configured only when requested, so this fails fast without a signing key.
  check(hasReleaseKey) { "Add signing/release.properties or configure release signing in local.properties before staging an APK." }
  dependsOn("assembleRelease")
  from(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
  into(layout.projectDirectory.dir("release"))
  rename("app-release.apk", "androidtweaker.apk")
}
