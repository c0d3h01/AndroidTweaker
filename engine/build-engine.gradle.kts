import javax.inject.Inject

/**
 * Builds the Rust engine for every ABI, or takes it from Gradle's cache while the sources are the same.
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
  sources.from(engine.dir("src"), engine.files("Cargo.toml", "Cargo.lock", "build.sh", "rust-toolchain.toml"))
  script.set(engine.file("build.sh"))
}
