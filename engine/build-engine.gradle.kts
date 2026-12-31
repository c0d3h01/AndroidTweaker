import javax.inject.Inject

/**
 * Builds the Rust engine and the measure library for every ABI, or takes it from Gradle's cache while the sources are the same.
 * shortcut: a new Rust or NDK version alone doesn't rebuild it, add them as inputs if that starts to matter.
 */
@CacheableTask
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

tasks.register<BuildEngine>("buildEngine") {
  val engine = rootProject.layout.projectDirectory.dir("engine")
  val measure = rootProject.layout.projectDirectory.dir("measure")
  sources.from(engine.dir("src"), engine.dir("scripts"), engine.files("Cargo.toml", "Cargo.lock", "build.sh", "rust-toolchain.toml"))
  sources.from(measure.dir("src"), measure.files("Cargo.toml", "Cargo.lock"))
  script.set(engine.file("build.sh"))
}
