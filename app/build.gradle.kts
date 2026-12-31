import java.security.MessageDigest
import java.util.HexFormat

plugins {
    id("com.android.application")
}

android {
    namespace = "cn.songge.prompt.probe"
    compileSdk = 37

    defaultConfig {
        applicationId = "cn.songge.prompt.probe"
        minSdk = 29
        targetSdk = 37
        ndk { abiFilters += "arm64-v8a" }
        testInstrumentationRunner = "cn.songge.prompt.probe.ModelSmoke"
        versionCode = 19
        versionName = "0.9.0-rc1"
    }
    // Both interface languages are available on first launch, even offline.
    bundle.language.enableSplit = false
    // Both AARs ship the same unused 32-bit x86 path. This build targets ARM64 only.
    packaging { jniLibs.excludes += "lib/x86/**" }
    androidResources { noCompress += "onnx" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// Keep the existing debug installation and its drafts separate from the signed app.
// The Kotlin namespace is independent of the app ID registered with Android.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.applicationId.set("cn.songge.pinecue")
    }
}

dependencies {
    implementation(files("libs/onnxruntime-android-1.22.0.aar"))
    implementation(files("libs/sherpa-onnx-static-link-onnxruntime-2.0.4.aar"))
    testImplementation("junit:junit:4.13.2")
}

val checkModel by tasks.registering {
    val assets = layout.projectDirectory.dir("src/main/assets/asr")
    doLast {
        val files = listOf("encoder-epoch-99-avg-1.int8.onnx", "decoder-epoch-99-avg-1.onnx",
            "joiner-epoch-99-avg-1.int8.onnx", "tokens.txt")
        val expected = mapOf(
            "../semantic/semantic.onnx" to "c21e55b313c57d56a2c35287b6ff2fb07e21880246601a35955867db1de045ce",
            "../semantic/vocab.txt" to "45bbac6b341c319adc98a532532882e91a9cefc0329aa57bac9ae761c27b291c"
        )
        expected.forEach { (name, hash) ->
            val file = assets.file(name).asFile
            check(file.isFile) { "请先运行 python3 tools/prepare_asr.py" }
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            check(HexFormat.of().formatHex(digest.digest()) == hash) {
                "BGE 文件不匹配，请运行 python3 tools/prepare_asr.py"
            }
        }
        check(files.all { assets.file(it).asFile.length() > 0 }) {
            "模型不完整，请先运行 python3 tools/prepare_asr.py"
        }
    }
}
tasks.named("preBuild") { dependsOn(checkModel) }
tasks.withType<Test>().configureEach {
    if (System.getenv("PROMPT_REPLAY_DIR") != null) outputs.upToDateWhen { false }
}
