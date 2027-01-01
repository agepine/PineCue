<p align="center"><img src="pinecue.svg" width="92" alt="青松提词图标"></p>

# 青松提词 · PineCue

一款在 Android 手机上离线运行的提词器。写好稿子，按自己的节奏说。读到哪儿，提词器就跟到哪儿。临时加一句话、停顿或重读时，也可以直接点按原文重新定位。

[English](README.en.md) · [GPL 3.0 许可](LICENSE) · [隐私与权限](PRIVACY.md) · [第三方组件](THIRD_PARTY.md)

**青松提词现已开源。** 本项目的自有代码采用 [GNU GPL 3.0](LICENSE)（仅第 3 版，`GPL-3.0-only`）。个人和企业都可以用于商业创作，也可以按协议修改、分享或销售软件。第三方组件保留各自的许可。

[从源码构建](BUILDING.md) · [参与贡献](CONTRIBUTING.md) · [反馈问题](https://github.com/agepine/PineCue/issues)

**公开测试版**　[下载已签名的 v0.9.0-rc2](https://github.com/agepine/PineCue/releases/tag/v0.9.0-rc2) · [对应源码](https://github.com/agepine/PineCue/tree/v0.9.0-rc2) · [源码 ZIP](https://github.com/agepine/PineCue/archive/refs/tags/v0.9.0-rc2.zip)

跟读从第一行开始。读到后面时，高亮行上方会尽量留出一到两行。想重读，点一下上方的原文即可。小窗优先显示当前行和下一行。

**历史版本**　[下载已签名的 v0.9.0-rc1](https://github.com/agepine/PineCue/releases/tag/v0.9.0-rc1) · [查看 RC1 对应源码](https://github.com/agepine/PineCue/tree/b27e48db74a3c6bfe7a659ee752e9ef11489d407) · [下载 RC1 源码 ZIP](https://github.com/agepine/PineCue/archive/b27e48db74a3c6bfe7a659ee752e9ef11489d407.zip)

原来的 v0.9.0-rc1 标签仅归档了发布文档。请用上面的链接获取对应源码。旧版 APK 仍按[发布时的使用条款](https://github.com/agepine/PineCue/blob/5a2447bf41cc4b32419d7dc66f842fe37fc60c02/LICENSE.md)提供，公开的自有源码按 GPL-3.0-only 授权。

## 源码导航

| 想了解什么 | 从这里开始 |
| --- | --- |
| 离线中英文识别 | [Speech.kt](app/src/main/java/cn/songge/prompt/probe/Speech.kt) |
| 跟读定位、跳读和重复句 | [Follow.kt](app/src/main/java/cn/songge/prompt/probe/Follow.kt) · [FollowTest.kt](app/src/test/java/cn/songge/prompt/probe/FollowTest.kt) |
| 语义增强与位置确认 | [Fusion.kt](app/src/main/java/cn/songge/prompt/probe/Fusion.kt) · [SemanticWorker.kt](app/src/main/java/cn/songge/prompt/probe/SemanticWorker.kt) |
| 麦克风与悬浮窗 | [MicService.kt](app/src/main/java/cn/songge/prompt/probe/MicService.kt) · [PromptWindow.kt](app/src/main/java/cn/songge/prompt/probe/PromptWindow.kt) |

## 开始使用

1. 打开 [GitHub Releases](https://github.com/agepine/PineCue/releases)，在 **Assets** 下下载文件名以 `-arm64.apk` 结尾的安装包。支持 Android 10 及以上的 ARM64 手机。标有 **Pre-release** 的版本供公开测试。
2. 初次使用可打开示例稿，选择「全屏跟读」，在开始跟读时授权麦克风。一边读，一边观察当前行高亮。
3. 要用手机原生相机录制，先选择悬浮模式，回到桌面后再打开相机。建议先录十秒，确认提词能跟上，也回听成片是否有人声。

| 使用场景 | 模式 | 需要注意 |
| --- | --- | --- |
| 练习口播、使用反光板 | 全屏跟读 | 可按反射方向选左右或上下镜像 |
| 在其他应用上方看稿 | 普通悬浮 | 需要系统允许在其他应用上层显示 |
| 使用无障碍悬浮窗口 | 无障碍悬浮 | 需要单独启用系统无障碍服务，可随时停用 |

不同系统对相机与提词器同时收音的处理不同。若系统将提词器静音，请先停录并检查音轨。提词器不控制相机，也无法判断相机成片是否有声。

**收起或锁定悬浮窗后仍会跟读。** 想暂时停止收音，请点暂停。结束本次跟读，请点结束或使用前台服务通知中的结束按钮。

## 稿件和设置

- 支持中文和英文离线语音识别。切换界面语言会保留原稿。语义增强可选，默认关闭。
- 可调整字号、切换浅色与深色、编辑术语、搜索稿件、置顶和恢复历史版本。
- 在稿件库选择「备份」保存未加密的 `.sgdraft` 文件。换手机或从早期测试版迁移时，请先在新版本中恢复并核对稿件，再考虑卸载旧版。回收站、历史版本和应用设置不在备份中。

## 反馈问题

请在 Issues 提供手机型号、系统版本、提词器版本、所用模式、收音设备和复现步骤。请使用示例稿复现，勿公开真实稿件、备份、录音、含正文的诊断记录或个人信息。

## 版权与许可

Copyright © 2026–2027 PineCue contributors. 本程序按 GNU 通用公共许可证第 3 版（仅此版本）发布，允许依照许可再分发和修改。在适用法律允许的范围内，本程序不提供任何担保，包括对适销性或特定用途适用性的默示担保。完整条款见 [LICENSE](LICENSE)。
