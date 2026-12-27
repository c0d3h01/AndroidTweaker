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
  rootProject.file("app/release.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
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
    versionCode = 351
    versionName = "3.6.0"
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
    release {
      signingConfig = signingConfigs.findByName("release")
      // scripts/baseline-profile.sh records with the original names; R8 translates them.
      val recording = providers.gradleProperty("recordProfile").isPresent
      isMinifyEnabled = !recording
      isShrinkResources = !recording
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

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

/** Builds the Rust engine for every ABI. Cargo itself skips what is up to date. */
abstract class BuildEngine @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
  @get:InputFiles
  @get:PathSensitive(PathSensitivity.RELATIVE)
  abstract val sources: ConfigurableFileCollection

  @get:Internal
  abstract val script: RegularFileProperty

  @get:OutputDirectory
  abstract val output: DirectoryProperty

  @TaskAction
  fun build() {
    exec.exec { commandLine("bash", script.get().asFile.path, output.get().asFile.path) }
  }
}

val buildEngine = tasks.register<BuildEngine>("buildEngine") {
  val engine = rootProject.layout.projectDirectory.dir("engine")
  sources.from(engine.dir("src"), engine.files("Cargo.toml", "Cargo.lock", "build.sh", "rust-toolchain.toml"))
  script.set(engine.file("build.sh"))
}

androidComponents.onVariants { variant ->
  variant.sources.jniLibs?.addGeneratedSourceDirectory(buildEngine, BuildEngine::output)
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
  implementation(libs.androidx.glance.appwidget)
  implementation(libs.androidx.work.runtime)
  implementation(libs.androidx.glance.material3)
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
  implementation(libs.androidx.graphics.shapes)
  implementation(libs.compose.material3.navigation.suite)
  implementation(libs.haze)
  implementation(libs.compose.material.icons)

  implementation(libs.hilt.android)
  ksp(libs.hilt.compiler)
  implementation(libs.androidx.hilt.navigation.compose)

  implementation(libs.shizuku.api)
  implementation(libs.shizuku.provider)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.turbine)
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
  check(hasReleaseKey) { "Configure release signing in local.properties before staging an APK." }
  dependsOn("assembleRelease")
  from(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
  into(layout.projectDirectory.dir("release"))
  rename("app-release.apk", "androidtweaker.apk")
}
