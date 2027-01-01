# PineCue · 青松提词

An offline Android teleprompter for talking to camera. Read at your own pace. Tap a line to reposition the prompt after an aside or a retake.

[中文](README.md) · [GPL 3.0](LICENSE) · [Privacy and permissions](PRIVACY.md) · [Third-party components](THIRD_PARTY.md)

**PineCue is open source.** Our code is available under the [GNU GPL version 3 only](LICENSE) (`GPL-3.0-only`). You can use PineCue for commercial productions, modify it, and share or sell copies under the license. Third-party components retain their own licenses.

[Build from source](BUILDING.md) · [Contribute](CONTRIBUTING.md) · [Report a bug](https://github.com/agepine/PineCue/issues)

**Public beta** · [Signed v0.9.0-rc2 build](https://github.com/agepine/PineCue/releases/tag/v0.9.0-rc2) · [Matching source](https://github.com/agepine/PineCue/tree/v0.9.0-rc2) · [Source ZIP](https://github.com/agepine/PineCue/archive/refs/tags/v0.9.0-rc2.zip)

The highlight starts on the first line. As you read, PineCue keeps one or two lines above it when space allows. Tap a previous line to read it again. Small windows prioritize the current and next lines.

**Previous release** · [Signed v0.9.0-rc1 build](https://github.com/agepine/PineCue/releases/tag/v0.9.0-rc1) · [Matching RC1 source](https://github.com/agepine/PineCue/tree/b27e48db74a3c6bfe7a659ee752e9ef11489d407) · [RC1 source ZIP](https://github.com/agepine/PineCue/archive/b27e48db74a3c6bfe7a659ee752e9ef11489d407.zip)

The original v0.9.0-rc1 tag contains release documentation only. Use the source links above for that build. The previously released APK retains its [original terms](https://github.com/agepine/PineCue/blob/5a2447bf41cc4b32419d7dc66f842fe37fc60c02/LICENSE.md). The published PineCue source is licensed under GPL-3.0-only.

## Explore the code

- [Offline speech recognition](app/src/main/java/cn/songge/prompt/probe/Speech.kt)
- [Script tracking](app/src/main/java/cn/songge/prompt/probe/Follow.kt) and [tests](app/src/test/java/cn/songge/prompt/probe/FollowTest.kt)
- [Semantic matching](app/src/main/java/cn/songge/prompt/probe/Fusion.kt) and [inference](app/src/main/java/cn/songge/prompt/probe/SemanticWorker.kt)
- [Microphone service](app/src/main/java/cn/songge/prompt/probe/MicService.kt) and [overlay](app/src/main/java/cn/songge/prompt/probe/PromptWindow.kt)

## First recording

1. Open [GitHub Releases](https://github.com/agepine/PineCue/releases) and download the file ending in `-arm64.apk` under **Assets**. You need an ARM64 phone running Android 10 or later. Builds marked **Pre-release** are for public testing.
2. Open the sample script or paste your own. Start in full screen and grant microphone access when prompted. Speech recognition runs on the device and supports Chinese and English.
3. To film with another camera app, choose an overlay, then open the camera from the home screen. Make a ten-second test recording and play it back. Android may silence one app when two apps request microphone input. A moving prompt alone cannot confirm that your video has sound.

Full screen supports horizontal and vertical mirroring for a physical teleprompter. The standard overlay needs permission to display over other apps. The optional accessibility overlay uses a separate service that you can disable in system settings.

**Locking or minimizing the overlay keeps the microphone active.** Pause to release the microphone, or end the session from the prompt or the foreground service notification.

## Moving your scripts

Export a local `.sgdraft` backup before changing devices or removing an earlier build. It contains active scripts, titles, pins and reading positions in an unencrypted file. History, trash and settings are excluded. Restore and check your scripts before uninstalling the previous app.

## Reporting an issue

Include the device, Android and PineCue versions, mode, microphone and steps to reproduce. Use the sample script. Keep private scripts, detailed traces, backups, recordings and personal information out of public issues.

## Copyright and license

Copyright © 2026–2027 PineCue contributors. You may redistribute and modify this program under the GNU General Public License, version 3 only. To the extent permitted by law, the program comes without warranty, including implied warranties of merchantability or fitness for a particular purpose. See [LICENSE](LICENSE) for the full terms.
