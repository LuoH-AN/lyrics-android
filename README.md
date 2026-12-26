# Lyrics Android · 桌面歌词

<p align="center">
  <img src="app/src/main/res/drawable-nodpi/ic_app_mark.png" width="88" height="88" alt="桌面歌词应用图标">
</p>

**让正在播放的音乐，拥有逐字动态歌词和跨应用悬浮歌词。**

桌面歌词是一款免费的 Android 歌词应用，源码公开。听歌时可以在主页欣赏动态歌词，也可以切到其他应用继续看悬浮歌词，还能把喜欢的歌词制作成分享卡片。

[下载正式版 APK](https://github.com/LuoH-AN/lyrics-android/releases/latest) · [English](README.en.md) · [问题与兼容性反馈](https://github.com/LuoH-AN/lyrics-android/issues)

**Android 8.0+ · arm64-v8a · 中文 / English**

如果它让你的听歌体验更好，欢迎点击仓库右上角的 **Star ⭐**，或把项目链接分享给喜欢看歌词的朋友。

## 主要特性

- **动态与滚动歌词**：内置 **自然 / 律动 / 极简 / 舒缓** 四套动态风格与风格化前奏/间奏显示，支持逐字动效与细节微调
- **主页画面定制**：支持专辑封面背景与 `0%–100%` 模糊强度调节、自定义封面形状（圆形 / 圆角方形 / 方形 / 花瓣形）及沉浸模式
- **桌面悬浮歌词**：跨应用悬浮显示，支持防误触锁定、双语显示、外观定制与快捷设置磁贴开关
- **多源搜词与歌词编辑**：多源并发快速匹配，支持 `.lrc` / `.yrc` 导入导出、逐字歌词编辑与单曲偏移记忆
- **歌词分享卡片**：最多选择 30 句歌词，支持四种背景、封面与图标位置/隐藏、字号/对齐/字体定制，附带译文并预览、保存或分享图片
- **双语与补充翻译**：优先展示原歌词译文，可选离线翻译包或自定义 OpenAI 兼容 API 补充翻译

## 安装与常见问题

1. 前往 [最新正式版](https://github.com/LuoH-AN/lyrics-android/releases/latest)，在 **Assets** 中下载以 `arm64-v8a.apk` 结尾的安装包，并安装到手机。
2. 打开桌面歌词，按应用提示授予 **通知使用权**，用于读取播放器公开的歌曲信息与播放进度。
3. 在音乐播放器中开始播放，再回到桌面歌词查看同步歌词。使用跨应用小窗时，还需要授予 **悬浮窗权限**。
4. 根据喜好调整动态风格、双语显示与小窗外观；也可以添加快捷设置磁贴，快速切换悬浮歌词。

### 看不到正在播放的歌曲？

确认已授予通知使用权，并且播放器正在播放、向 Android 系统提供媒体会话信息。不同播放器和手机系统的表现可能不同，欢迎提交 [兼容性实测记录](https://github.com/LuoH-AN/lyrics-android/issues/new?template=bug_report.md)。

### 歌词没有找到，或时间不对？

先检查网络与歌词源。歌词匹配取决于外部歌词源和歌曲版本，也可以导入自己的 `.lrc` / `.yrc` 文件；时间偏移可单独调整并为歌曲记忆。

### 切到后台后小窗停止？

检查悬浮窗权限，以及手机系统对桌面歌词的后台运行和电池限制。

### 正式版与 Nightly 怎么选？

日常使用请选择 [正式版](https://github.com/LuoH-AN/lyrics-android/releases/latest)。想体验开发中的功能，可以下载 [Nightly](https://github.com/LuoH-AN/lyrics-android/releases/tag/nightly)；它是预发布版本，使用独立应用包和不同签名。

使用统计默认开启，可在 **设置 → 关于应用 → 帮助改进** 关闭。数据处理和第三方服务说明可在应用内隐私页面查看。

## 参与项目

- **反馈与实测**：提交手机系统、播放器、应用版本及复现步骤；正常工作的兼容性记录也很有帮助。
- **改进与贡献**：欢迎通过 [Issue](https://github.com/LuoH-AN/lyrics-android/issues) 讨论建议，或提交 Pull Request。
- **分享项目**：转发仓库或下载页面；[中英文介绍文案](docs/promotion.md) 可直接复制使用。

## 许可

由 [LuoH-AN](https://github.com/LuoH-AN) 维护，源自 [desktop-lyrics](https://github.com/tcrrrry/desktop-lyrics)。新增内容采用 [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/deed.zh-hans)，第三方内容保留各自许可，详见 [第三方许可](licenses)。
