# 第三方组件 · Third-party components

青松提词 v0.9.0-rc1 的模型和运行库随 APK 分发，均在设备上运行。安装后可在「设置 → 关于青松提词 → 第三方许可」离线查看许可全文。

PineCue v0.9.0-rc1 includes the following models and libraries. They run on the device. Open Settings → About PineCue → Third-party licenses for the full notices offline.

| 用途 · Purpose | 组件和来源 · Component and source | 许可 · License |
| --- | --- | --- |
| 中英语音识别 · Speech recognition | [Streaming Zipformer, Chinese and English](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20/tree/98590b7ed6443e77b714204da2757d75e1a642f4) · [Original model](https://huggingface.co/pfluo/k2fsa-zipformer-chinese-english-mixed) | [Apache 2.0](third-party-licenses/models.txt) |
| 可选语义匹配 · Optional semantic matching | [BAAI/bge-small-zh-v1.5](https://huggingface.co/BAAI/bge-small-zh-v1.5/tree/7999e1d3359715c523056ef9478215996d62a620) | [MIT](third-party-licenses/models.txt) |
| 语音引擎 · Speech engine | [sherpa-onnx 2.0.4](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.4) | [Apache 2.0](third-party-licenses/engines.txt) · [Dependency notices](third-party-licenses/speech.txt) |
| 语音推理 · Speech inference | [ONNX Runtime 1.28.2](https://github.com/microsoft/onnxruntime/tree/v1.28.2) | [MIT](third-party-licenses/engines.txt) · [Third-party notices](third-party-licenses/ort-static.txt) |
| 语义推理 · Semantic inference | [ONNX Runtime Android 1.22.0](https://github.com/microsoft/onnxruntime/tree/v1.22.0) | [MIT](third-party-licenses/engines.txt) · [Third-party notices](third-party-licenses/ONNX-Runtime-ThirdPartyNotices.txt) |
| 标准库 · Standard library | [Kotlin 2.2.10](https://github.com/JetBrains/kotlin/tree/v2.2.10) | [Apache 2.0](third-party-licenses/engines.txt) |

语义增强默认关闭。青松提词使用智源发布的原始 FP32 权重、配置和词表，在构建时将权重转换为输出 CLS 向量的 ONNX 模型，未额外训练或量化。语音库的依赖声明覆盖上游构建中可能使用的组件。

Semantic matching is off by default. PineCue uses BAAI’s original FP32 checkpoint, configuration and vocabulary. We exported the checkpoint to ONNX with CLS output without further training or quantization. Speech dependency notices cover components that may be included in the upstream build.

## 许可范围 · Scope

上面的许可适用于对应的第三方组件。青松提词自有代码采用 [GPL-3.0-only](LICENSE)。可在[第三方许可目录](third-party-licenses/)查阅各组件的许可和声明。

The licenses above apply to their respective components. PineCue’s own code is licensed under [GPL-3.0-only](LICENSE). See [third-party notices](third-party-licenses/) for the individual license texts.

## Eigen · MPL 2.0

下表给出上游构建清单中的 Eigen 源码与补丁。对应文件按 [Mozilla Public License 2.0](https://www.mozilla.org/MPL/2.0/) 提供。两个 ONNX Runtime 版本指定了相同的 Eigen 提交。1.28.2 的构建还列出了两个补丁。

The following sources and patches correspond to the upstream build manifests. Covered files are available under the [Mozilla Public License 2.0](https://www.mozilla.org/MPL/2.0/). Both ONNX Runtime versions specify the same Eigen commit. The 1.28.2 build also lists two patches.

| 上游构建清单 · Build manifest | 源码下载 · Source |
| --- | --- |
| [sherpa-onnx 2.0.4](https://github.com/k2-fsa/sherpa-onnx/blob/v2.0.4/cmake/eigen.cmake) | [Eigen 5.0.1 · tar.gz](https://gitlab.com/libeigen/eigen/-/archive/5.0.1/eigen-5.0.1.tar.gz) |
| ONNX Runtime [1.22.0](https://github.com/microsoft/onnxruntime/blob/v1.22.0/cmake/deps.txt) · [1.28.2](https://github.com/microsoft/onnxruntime/blob/v1.28.2/cmake/deps.txt) | [Eigen 1d8b82b · ZIP](https://github.com/eigen-mirror/eigen/archive/1d8b82b0740839c0de7f1242a3585e3390ff5f33/eigen-1d8b82b0740839c0de7f1242a3585e3390ff5f33.zip) |
| [ONNX Runtime 1.28.2 · 构建步骤 / Build steps](https://github.com/microsoft/onnxruntime/blob/v1.28.2/cmake/external/eigen.cmake) | [1. s390x-build.patch](https://raw.githubusercontent.com/microsoft/onnxruntime/v1.28.2/cmake/patches/eigen/s390x-build.patch) → [2. s390x-build-werror.patch](https://raw.githubusercontent.com/microsoft/onnxruntime/v1.28.2/cmake/patches/eigen/s390x-build-werror.patch) |

如有下载问题，请通过 [Issues](https://github.com/agepine/PineCue/issues) 联系维护者。For help obtaining the source, please open an issue.

## 构建工具 · Build tools

[Gradle Wrapper 9.3.1](https://github.com/gradle/gradle/tree/v9.3.1) · [License](third-party-licenses/gradle-LICENSE.txt) · [Notice](third-party-licenses/gradle-NOTICE.txt)

构建脚本按固定版本下载模型和运行库，保留原始许可。仓库中未提交这些权重和 AAR。The build downloads pinned models and runtime libraries under their original licenses. Their weights and AARs are excluded from Git.
