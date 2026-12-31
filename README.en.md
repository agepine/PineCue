# PineCue · 青松提词

An offline Android teleprompter for talking to camera. Read at your own pace. Tap a line to reposition the prompt after an aside or a retake.

[中文](README.md) · [Software license](LICENSE.md) · [Privacy and permissions](PRIVACY.md) · [Third-party components](THIRD_PARTY.md)

**PineCue is free to use and its app source is private.** Individuals and organizations can use it for live streams, ads and paid videos. Please share the official download link. Reselling, redistributing or rebranding the app for publication requires separate authorization unless permitted by law. Third-party components retain their own licenses.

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
