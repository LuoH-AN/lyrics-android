# Lyrics Android · Desktop Lyrics

<p align="center">
  <img src="app/src/main/res/drawable-nodpi/ic_app_mark.png" width="88" height="88" alt="Desktop Lyrics app icon">
</p>

**Animated, word-by-word lyrics for your music, with a floating overlay across apps.**

Desktop Lyrics is a free Android lyrics companion with publicly available source code. Follow your music on an animated lyrics screen, keep lyrics visible while using other apps, and turn your favorite lines into shareable cards.

[Download the stable APK](https://github.com/LuoH-AN/lyrics-android/releases/latest) · [中文](README.md) · [Report an issue or compatibility result](https://github.com/LuoH-AN/lyrics-android/issues)

**Android 8.0+ · arm64-v8a · English / Chinese**

If it improves your listening experience, **star this repository ⭐** or share the project with someone who enjoys following lyrics.

## Features

- **Animated and scrolling lyrics**: four motion styles, word-by-word animation, intro and interlude visuals, and adjustable effects.
- **Customizable home screen**: album-art backgrounds with 0–100% blur, cover shapes, and an immersive mode.
- **Floating lyrics across apps**: bilingual display, customizable appearance, a position lock to avoid accidental touches, and a Quick Settings tile.
- **Lyrics search and editing**: concurrent lookup across multiple sources, `.lrc` / `.yrc` import and export, word-timing editing, and saved offsets for individual songs.
- **Shareable lyric cards**: select up to 30 lines, choose from four backgrounds, customize cover and icon placement, fonts and alignment, include translations, then preview, save, or share an image.
- **Bilingual lyrics and translation**: use translations supplied with lyrics, or optionally supplement them with offline translation packs or your own OpenAI-compatible API.

## Install and get started

1. Open the [latest stable release](https://github.com/LuoH-AN/lyrics-android/releases/latest) and download the file ending in `arm64-v8a.apk` from **Assets**. Install it on your phone.
2. Launch Desktop Lyrics and grant **Notification access** when prompted. This lets the app read song information and playback progress exposed by your music player.
3. Start playing music in your player, then return to Desktop Lyrics. Grant **Display over other apps** permission to use the floating overlay.
4. Adjust the motion style, bilingual display, and overlay appearance. You can also add the Quick Settings tile to toggle floating lyrics.

### The current song does not appear

Check notification access and make sure your player is playing music and exposes an Android media session. Compatibility depends on the player and phone software. Working configurations are welcome in [compatibility reports](https://github.com/LuoH-AN/lyrics-android/issues/new?template=bug_report.md), too.

### Lyrics are missing or out of sync

Check your network and lyrics sources. Matching depends on external sources and the recording version. You can import your own `.lrc` / `.yrc` file and adjust a saved offset for the song.

### The floating overlay stops in the background

Check overlay permission and your phone's background activity and battery restrictions for Desktop Lyrics.

### Stable or Nightly?

Use the [stable release](https://github.com/LuoH-AN/lyrics-android/releases/latest) for everyday listening. [Nightly](https://github.com/LuoH-AN/lyrics-android/releases/tag/nightly) offers development builds as prereleases, with a separate application package and signing identity.

Usage analytics is enabled by default. You can disable it in **Settings → About → Help improve the app**. The in-app privacy page explains data handling and third-party services.

## Contribute and share

- **Feedback and compatibility**: include your phone software, player, app version, and reproduction steps. Reports of working configurations help other listeners, too.
- **Improvements**: discuss ideas in an [issue](https://github.com/LuoH-AN/lyrics-android/issues), or contribute a pull request.
- **Share the project**: link to the repository or download page. [English and Chinese introduction drafts](docs/promotion.md) are available to reuse.

## Credits and license

Maintained by [LuoH-AN](https://github.com/LuoH-AN), based on [desktop-lyrics](https://github.com/tcrrrry/desktop-lyrics). Added content is licensed under [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/). Third-party content retains its respective licenses; see [third-party notices](licenses).
