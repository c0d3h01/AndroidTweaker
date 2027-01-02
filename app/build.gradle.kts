import com.android.build.api.artifact.ArtifactTransformationRequest
import com.android.build.api.artifact.SingleArtifact
import java.util.Properties
import javax.inject.Inject
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
  alias(libs.plugins.hilt)
  alias(libs.plugins.room)
}

fun properties(path: String) = Properties().apply { rootProject.file(path).takeIf { it.exists() }?.inputStream()?.use(::load) }

// The project's keys are not in the repository. A fork can set its own in local.properties.
val localProps = properties("local.properties")
val ownKey = localProps.getProperty("KEYSTORE_FILE")?.let { rootProject.file(it) }
val projectKeys = rootProject.file("signing").takeIf { ownKey == null && it.resolve("new").isDirectory }
val releaseKey = ownKey ?: projectKeys?.resolve("new/release.keystore")

android {
  namespace = "com.c0d3h01.androidtweaker"
  compileSdk {
    version = release(37) { minorApiLevel = 2 }
  }

  defaultConfig {
    applicationId = "com.c0d3h01.androidtweaker"
    minSdk = 26
    targetSdk = 36
    versionCode = 370
    versionName = "3.6.0"
    manifestPlaceholders["appLabel"] = "@string/app_name"
    // The updater reads releases from this GitHub repository.
    buildConfigField("String", "UPDATE_REPOSITORY", "\"c0d3h01/AndroidTweaker\"")
  }

  signingConfigs {
    if (releaseKey != null) {
      create("release") {
        storeFile = releaseKey
        storePassword = localProps.getProperty("KEYSTORE_PASSWORD") ?: projectKeys?.resolve("new/password.txt")?.readText()?.trim()
        keyAlias = localProps.getProperty("KEY_ALIAS", "androidtweaker")
        keyPassword = localProps.getProperty("KEY_PASSWORD") ?: storePassword
      }
    }
  }

  buildTypes {
    // Android updates an app only when the key stays the same, so every build uses the project key.
    // Without it, debug and preview use the debug key of this computer.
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

  // One APK for each processor type, and one with all of them. Only for a release, because trying a change needs one.
  splits.abi {
    isEnable = providers.gradleProperty("splitApks").isPresent
    reset()
    include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
    isUniversalApk = true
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

  val measure = rootProject.layout.projectDirectory.dir("measure/target/release")
  testOptions.unitTests {
    isReturnDefaultValues = true
    isIncludeAndroidResources = true
    all {
      // The same Rust code as on the phone, built for this computer by :domain.
      it.dependsOn(":domain:buildMeasure")
      it.inputs.file(measure.file(System.mapLibraryName("measure"))).withPathSensitivity(PathSensitivity.NONE)
      it.systemProperty("java.library.path", measure.asFile.path)
      // Robolectric loads the app again for each Android version, but Java takes a library only once.
      it.systemProperty("org.robolectric.packagesToNotAcquire", "com.c0d3h01.androidtweaker.domain.measure.Native")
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
        it.exclude("**/screenshots/**", "**/SplashScreenTest*", "**/StateRecoveryTest*", "**/UpdateManagerTest*", "**/ApkVerifierTest*", "**/LauncherIconsTest*")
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

/**
 * Links the new key to the one that signed 3.6.0 and older, so that every build installs over every other one.
 * Android 9 and newer check the new key; Android 8 only understands the old one, so both sign.
 */
abstract class LinkOldKey @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
  @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val unlinked: DirectoryProperty
  @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val keys: DirectoryProperty
  @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val apksigner: RegularFileProperty
  @get:OutputDirectory abstract val linked: DirectoryProperty
  @get:Internal abstract val request: Property<ArtifactTransformationRequest<LinkOldKey>>

  @TaskAction
  fun link() {
    val folder = keys.get().asFile
    val old = Properties().apply { folder.resolve("release.properties").inputStream().use(::load) }
    request.get().submit(this) { apk ->
      val source = File(apk.outputFile)
      val target = linked.get().asFile.resolve(source.name)
      exec.exec {
        environment("OLD_PASSWORD", old.getProperty("KEYSTORE_PASSWORD"))
        // Android Studio starts without the shell's PATH, so use the Java that runs Gradle.
        commandLine(
          File(System.getProperty("java.home"), "bin/java"), "-jar", apksigner.get().asFile, "sign",
          "--lineage", folder.resolve("new/key-rotation.lineage"), "--rotation-min-sdk-version", "28",
          "--ks", folder.resolve("release.keystore"), "--ks-key-alias", "androidtweaker", "--ks-pass", "env:OLD_PASSWORD",
          "--next-signer", "--ks", folder.resolve("new/release.keystore"), "--ks-key-alias", "androidtweaker",
          "--ks-pass", "file:${folder.resolve("new/password.txt")}",
          "--v4-signing-enabled", "false", "--out", target, source,
        )
      }
      target
    }
  }
}

if (projectKeys != null) {
  androidComponents.onVariants { variant ->
    val link = tasks.register<LinkOldKey>("link${variant.name.replaceFirstChar(Char::uppercase)}OldKey") {
      keys.set(projectKeys)
      apksigner.set(androidComponents.sdkComponents.sdkDirectory.map { it.file("build-tools/${android.buildToolsVersion}/lib/apksigner.jar") })
    }
    val transformation = variant.artifacts.use(link)
      .wiredWithDirectories(LinkOldKey::unlinked, LinkOldKey::linked)
      .toTransformMany(SingleArtifact.APK)
    link.configure { request.set(transformation) }
  }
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

// Stages the signed release APKs in app/release (make release): androidtweaker.apk for every phone,
// and one like androidtweaker-arm64-v8a.apk for each processor type. Git ignores them; `make publish` uploads them.
val hasReleaseKey = releaseKey != null
tasks.register<Copy>("stageReleaseApk") {
  // Configured only when requested, so this fails fast without a signing key.
  check(hasReleaseKey) { "Add the signing/ folder or your own key in local.properties before staging an APK." }
  check(providers.gradleProperty("splitApks").isPresent) { "Run make release, or add -PsplitApks." }
  dependsOn("assembleRelease")
  from(layout.buildDirectory.dir("outputs/apk/release")) { include("app-*-release.apk") }
  into(layout.projectDirectory.dir("release"))
  rename("app-universal-release.apk", "androidtweaker.apk")
  rename("app-(.+)-release.apk", "androidtweaker-$1.apk")
}
