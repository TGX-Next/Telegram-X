// region @MadeByLLM("gpt-6", id = "android13-arm64")
plugins {
  id("java-toolchain-convention")
  id(libs.plugins.android.library.get().pluginId)
  id("tgx-module")
}

dependencies {
  implementation(libs.androidx.annotation)
}

tasks.withType(JavaCompile::class.java).configureEach {
  // A rule of JUnit for tests of jni_zero, and the AV1 codecs, whose native code isn't built
  exclude(
    "org/jni_zero/JniResetterRule.java",
    "org/webrtc/Dav1dDecoder.java",
    "org/webrtc/LibaomAv1Encoder.java"
  )
  options.compilerArgs.addAll(listOf(
    "-Xlint:-rawtypes",
    "-Xlint:-cast",
    "-Xlint:-deprecation"
  ))
}

android {
  lint {
    disable += arrayOf(
      "ObsoleteSdkInt",
      "MissingPermission",
      "InlinedApi",
      "NewApi",
      "UseRequiresApi",
      "Range",
      "WrongConstant"
    )
  }

  defaultConfig {
    consumerProguardFiles("consumer-rules.pro")
  }

  sourceSets.named<com.android.build.api.dsl.AndroidSourceSet>("main") {
    val webrtcDir = "./../app/jni/tgvoip/third_party/webrtc"
    java.directories.addAll(listOf(
      "${webrtcDir}/rtc_base/java/src",
      "${webrtcDir}/sdk/android/api",
      "${webrtcDir}/sdk/android/src/java",
      "${webrtcDir}/generated/java",
      "./../app/jni/tgvoip/third_party/webrtc_deps/third_party/jni_zero/java/src",
      "../thirdparty/WebRTC/src/java"
    ))
  }

  namespace = "tgx.tgcalls"
}
// endregion
