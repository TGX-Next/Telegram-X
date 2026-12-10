// region @MadeByLLM("gpt-6", id = "tmath-renderer")
package tgx.gradle.task

import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import tgx.gradle.AndroidCargo
import tgx.gradle.createEmptyDir
import tgx.gradle.requireDir
import tgx.gradle.requireFile

@CacheableTask
abstract class BuildTmathTask : BuildNativeLibraryTask() {
  @get:Internal
  abstract val rustDir: DirectoryProperty

  @get:Input
  abstract val rustVersion: Property<String>

  @get:Input
  abstract val branchProtection: Property<Boolean>

  @get:OutputDirectory
  abstract val assetsDir: DirectoryProperty

  @TaskAction
  fun buildTmath() {
    val source = requireDir(inputDir.get().asFile)
    val build = buildDir.get().asFile.apply { mkdirs() }
    val cargo = AndroidCargo(
      rustDir.get().asFile,
      rustVersion.get(),
      abi.get(),
      branchProtection.get()
    )
    val command = cargo.command("--release", "--package", "tmath-c") +
      if (cargo.buildsStd) arrayOf("-Zbuild-std=std,panic_unwind") else emptyArray()
    runCommands(
      "tmath",
      cargo.environment(build, cargo.rustFlags(source, "tmath")),
      source,
      build.resolve("build.log"),
      mapOf("cargo" to command),
      AndroidCargo::inherits
    )
    fs.sync {
      from(requireFile(build.resolve("${cargo.target}/release/libtmath_c.a")))
      into(outputDir.get())
    }
    val assets = createEmptyDir(fs, assetsDir.get().asFile)
    fs.copy {
      from(source.resolve("LICENSE"), source.resolve("NOTICE"))
      into(assets.resolve("tmath"))
    }
    fs.copy {
      from(requireDir(source.resolve("replay/fonts")))
      into(assets.resolve("tmath/res/fonts"))
    }
  }
}
// endregion
