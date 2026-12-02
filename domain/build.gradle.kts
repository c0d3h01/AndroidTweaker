import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Pure Kotlin: models, policies and command/config builders. No Android, no I/O.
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
