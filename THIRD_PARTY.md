# 第三方组件 · Third-party components

青松提词 v0.9.0-rc1 的模型和运行库随 APK 分发，均在设备上运行。安装后可在「设置 → 关于青松提词 → 第三方许可」离线查看许可全文。

PineCue v0.9.0-rc1 includes the following models and libraries. They run on the device. Open Settings → About PineCue → Third-party licenses for the full notices offline.

| 用途 · Purpose | 组件和来源 · Component and source | 许可 · License |
| --- | --- | --- |
| 中英语音识别 · Speech recognition | [Streaming Zipformer, Chinese and English](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-bilingual-zh-en-2023-02-20/tree/98590b7ed6443e77b714204da2757d75e1a642f4) · [Original model](https://huggingface.co/pfluo/k2fsa-zipformer-chinese-english-mixed) | [Apache 2.0](models.txt) |
| 可选语义匹配 · Optional semantic matching | [BAAI/bge-small-zh-v1.5](https://huggingface.co/BAAI/bge-small-zh-v1.5/tree/7999e1d3359715c523056ef9478215996d62a620) | [MIT](models.txt) |
| 语音引擎 · Speech engine | [sherpa-onnx 2.0.4](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.4) | [Apache 2.0](engines.txt) · [Dependency notices](speech.txt) |
| 语音推理 · Speech inference | [ONNX Runtime 1.28.2](https://github.com/microsoft/onnxruntime/tree/v1.28.2) | [MIT](engines.txt) · [Third-party notices](ort-static.txt) |
| 语义推理 · Semantic inference | [ONNX Runtime Android 1.22.0](https://github.com/microsoft/onnxruntime/tree/v1.22.0) | [MIT](engines.txt) · [Third-party notices](ONNX-Runtime-ThirdPartyNotices.txt) |
| 标准库 · Standard library | [Kotlin 2.2.10](https://github.com/JetBrains/kotlin/tree/v2.2.10) | [Apache 2.0](engines.txt) |

语义增强默认关闭。青松提词使用智源发布的原始 FP32 权重、配置和词表，在构建时将权重转换为输出 CLS 向量的 ONNX 模型，未额外训练或量化。语音库的依赖声明覆盖上游构建中可能使用的组件。

Semantic matching is off by default. PineCue uses BAAI’s original FP32 checkpoint, configuration and vocabulary. We exported the checkpoint to ONNX with CLS output without further training or quantization. Speech dependency notices cover components that may be included in the upstream build.
