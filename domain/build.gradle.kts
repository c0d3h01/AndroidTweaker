import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Models, policies and command/config builders, and the border to the Rust in measure/. No Android.
plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.kotlin.serialization)
}

java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
  compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
}

dependencies {
  api(libs.kotlinx.serialization.json)
  testImplementation(libs.junit)
}

// The tests run the same Rust code as the phone, built for this computer.
val measure = rootProject.layout.projectDirectory.dir("measure")
val buildMeasure = tasks.register<Exec>("buildMeasure") {
  workingDir(measure)
  // Android Studio starts without the shell's PATH.
  // Through rustup, because plain cargo can start installing Android targets while :app:buildEngine does.
  commandLine(
    "bash", "-c",
    "PATH=\$PATH:\$HOME/.cargo/bin; if command -v rustup >/dev/null; then rustup run stable cargo build --release --locked; else cargo build --release --locked; fi",
  )
}
tasks.test {
  dependsOn(buildMeasure)
  inputs.file(measure.file("target/release/${System.mapLibraryName("measure")}")).withPathSensitivity(PathSensitivity.NONE)
  systemProperty("java.library.path", measure.dir("target/release").asFile.path)
}
