# 从源码构建 · Build from source

**Android 10+ · ARM64**　使用 Android SDK Platform 37、Build Tools 36.0.0、JDK 17 或更高版本、Python 及 curl。设置 `ANDROID_HOME` 和 `JAVA_HOME`，在项目根目录执行下列命令。首次构建需要联网下载依赖，运行时可离线。下方命令适用于 macOS 或 Linux。

Install Android SDK Platform 37, Build Tools 36.0.0, JDK 17 or newer, Python and curl. Set `ANDROID_HOME` and `JAVA_HOME`. Run these commands from the project root on macOS or Linux. Initial setup downloads dependencies. The app runs offline.

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r tools/bge-requirements.txt
.venv/bin/python tools/prepare_asr.py
./gradlew :app:testDebugUnitTest :app:lintRelease :app:assembleDebug
```

调试包位于 `app/build/outputs/apk/debug/app-debug.apk`。用 Android Studio 或 adb 安装到 ARM64 测试设备。无需官方签名密钥。请先备份本地稿件，避免卸载旧版本时丢失数据。

Install the debug APK on an ARM64 test device with Android Studio or adb. No official signing key is required. Back up any scripts before removing a previous installation.

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:assembleRelease
```

| Build | Application ID | Output |
| --- | --- | --- |
| Debug | `cn.songge.prompt.probe` | `app/build/outputs/apk/debug/app-debug.apk` |
| Unsigned release | `cn.songge.pinecue` | `app/build/outputs/apk/release/app-release-unsigned.apk` |

## 模型和验证 · Models and checks

- [准备脚本](tools/prepare_asr.py)下载中英 Zipformer、BGE 原始权重和两个 AAR，并校验 SHA-256。[转换脚本](tools/export_bge.py)离线导出 FP32 ONNX，进行 7 组对照。实测环境为 macOS ARM64、Python 3.9.6 和 JBR 25。导出字节可能因环境不同而变化。若摘要不匹配，请核对 Python、依赖版本与上游文件，保留完整性检查。
- [The setup script](tools/prepare_asr.py) verifies pinned Zipformer, BGE and runtime downloads. [The exporter](tools/export_bge.py) produces FP32 ONNX locally and runs seven reference checks. Tested on macOS ARM64 with Python 3.9.6 and JBR 25. If the export digest differs, compare your Python environment, dependency versions and upstream files before proceeding. Keep integrity checks enabled.
- 默认单元测试在缺少本地数据时跳过可选回放。若要运行，请把 `PROMPT_REPLAY_DIR` 指向仅存本机的测试目录，其中放入一份 `sample.txt` 和 `sample-test.tsv`。TSV 每行按制表符分隔，依次为音频毫秒、到达毫秒、分段编号、结束标记（0 或 1）及识别文本。运行时会在此目录生成 .trace 文件。
- The optional replay test skips without local fixtures. Set `PROMPT_REPLAY_DIR` to a private directory with `sample.txt` and `sample-test.tsv`. TSV columns are audio time in ms, arrival time in ms, segment number, final flag (0 or 1) and recognized text. The test writes a local trace in that directory.

## 发行 · Distribution

发布自己的版本请使用自己的签名和应用标识，注明修改，提供所分发版本的对应源码。请遵守 [GPL 3.0](LICENSE) 和[第三方许可](THIRD_PARTY.md)。请勿上传本地凭据、个人稿件、日志、模型缓存或构建输出。

Use your own signing key and application ID for independently distributed builds. Identify changes and provide the source corresponding to your build. Follow the [GPL](LICENSE) and [third-party licenses](THIRD_PARTY.md). Keep credentials, personal scripts, logs, model caches and build outputs out of commits.
