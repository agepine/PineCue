# 青松提词 PineCue · 隐私与权限

本说明适用于青松提词 Android 离线版。应用无需注册账号，未申请联网权限。应用内不含广告或在线统计服务。以下说明涵盖应用本身，您另外使用的相机、文件服务和 GitHub 各自处理其服务中的数据。

## 语音和悬浮窗

- 启动跟读或收音测试时，应用需要使用麦克风。实时语音识别和可选的语义匹配均在手机上完成。青松提词不保存原始录音、不拍摄视频，也不会将语音或稿件发给模型提供方。
- 跟读使用麦克风类型的前台服务。单独全屏跟读完全离开前台后暂停。悬浮跟读在切到相机、锁定或收起悬浮窗时仍可收音。请点暂停或结束来停止收音，亦可在系统设置撤回麦克风权限。
- 普通悬浮需允许在其他应用上层显示。无障碍悬浮使用用户手动开启的无障碍服务显示提词窗口，不检索其他应用的屏幕内容，不模拟手势。两种模式下系统的麦克风共享行为可能不同。可在系统无障碍设置中停用该服务。拒绝相关权限不影响文稿编辑。

## 本地保存、导出和删除

文稿正文、标题、进度、置顶、部分历史版本、回收站、术语、偏好与最近的诊断摘要保存在应用私有空间。诊断摘要包括收音状态、输入类型和跟读统计。运行期间系统日志可能保留收音状态和诊断摘要。

「记录详细跟读过程」默认关闭。启用后，应用会在本地保留最近一次跟读的最多 500 条明细，可能包含语音识别文字和原稿片段。关闭此开关会清除明细。删除稿件后，如需移除这些片段，请同时关闭该开关。

可从稿件库删除稿件并在回收站彻底删除。在 Android 设置中清除应用存储会删除本地稿件与设置，请先确认需要保留的内容已备份。通过系统文件选择器导出的 .sgdraft 文件未经加密，由您选择位置。如果选择第三方文件服务，文件可能由该服务同步。清除应用数据或卸载后，已导出的备份需到保存位置另行删除。

如需反馈应用行为，请通过本仓库 Issues 联系维护者。该渠道公开可见，请勿发送个人信息、文稿或诊断原文。

---

## Privacy and permissions

The offline Android app has no internet permission, account, ads or online analytics. Speech recognition and optional semantic matching run on your phone. PineCue does not save raw recordings, record video or send audio or scripts to model providers.

Following and microphone tests use a microphone foreground service. Leaving standalone full screen pauses capture once the reader is no longer visible. Switching to the camera, locking the overlay or collapsing it can leave capture running. Pause or end the session to stop capture. You can also revoke microphone access in Android settings.

The standard overlay needs permission to draw over other apps. The optional accessibility service displays a prompt without retrieving window contents or performing gestures. Microphone sharing may differ between modes. Disable the service in Android accessibility settings at any time. Editing scripts does not require these permissions.

Scripts, titles, pins, progress, revisions, trash, terms, settings and diagnostic summaries are stored locally. Audio status and diagnostic summaries may appear in system logs. Detailed tracing is off by default. When enabled, it keeps up to 500 events for the last session, including possible speech transcripts and script excerpts. Turn it off to clear these entries, including after deleting a script.

Remove scripts from trash to delete them permanently. Clearing app storage removes local data. Backups exported through the system file picker are unencrypted. A third-party storage provider may sync them. Delete exported files separately. Your camera app, storage service and GitHub operate independently. For support, use this repository’s public Issues without posting personal information or private content.
