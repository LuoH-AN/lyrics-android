const fs = require('node:fs');
const assert = require('node:assert/strict');

const base = 'app/src/main/kotlin/com/luoh/music/lrc/';
const main = fs.readFileSync(base + 'MainActivity.kt', 'utf8');
const loader = fs.readFileSync(base + 'data/lyrics/HomeLyricsLoader.kt', 'utf8');
const readHome = name => fs.readFileSync(base + 'ui/home/' + name, 'utf8');
const player = readHome('HomePlayer.kt');
const home = ['ComposeHomeScreen.kt', 'HomeLyricsStage.kt', 'HomeActions.kt', 'HomePresentationState.kt']
  .map(readHome).join('\n') + player;
assert.doesNotMatch(main + home, /\bWebView\b|JavascriptInterface|evaluateJavascript|home_lyrics\.html/);
assert.match(home, /LazyColumn\(/, 'lyrics must be rendered in a real Compose scrolling list');
assert.match(home, /Slider\(/, 'playback progress must remain adjustable');
assert.match(home, /SmoothBottomSheet\(/, 'home actions must use the upstream Agora sheet');
for (const status of ['R.string.nothing_playing', 'R.string.finding_lyrics', 'R.string.no_lyrics_found']) assert.ok(home.includes(status));
assert.doesNotMatch(home, /现在，专注听歌|先在音乐应用中播放一首歌|获取完成后会自动显示|home_empty_detail/);
assert.match(home, /state\.actions\?\.retryLyrics\(\)/);
assert.match(home, /state\.actions\?\.editCustomLyrics\(\)/);
assert.match(home, /state\.actions\?\.exportLrc\(\)/);
assert.ok(home.includes('R.string.export_lrc_lyrics'));
assert.match(loader,
  /LyricParser\.parse\(\s*payload\.lyrics,\s*payload\.translated,\s*payload\.word,\s*allowPartialWords\s*=\s*payload\.source\s*==\s*CustomLyricsStore\.SOURCE\s*,?\s*\)/,
  'home must parse lyrics, translations and word timing, allowing partial words only for custom lyrics');
assert.match(main, /HomeTranslationController\(/);
assert.match(main, /exportLrcLauncher/);
assert.match(main, /LyricExporter\.buildLrc\(currentTrack, currentArtist, lrc, currentLrcTranslated\)/);
assert.match(main, /home\.setOverlayState\(LyricsOverlayService\.isRunning\)/,
  'overlay feedback must follow the actual service state');
assert.match(player, /state\.actions\?\.toggleOverlay\(\)/);
assert.doesNotMatch(player, /overlayRunning\s*=|setOverlayState\(/, 'clicks must wait for service confirmation');
assert.match(home, /collectIsDraggedAsState\(/, 'manual scrolling must pause automatic lyric travel');
assert.match(home, /allowProgrammaticScrollMotion/, 'system and app motion policy must also apply to lyric travel');
assert.match(home, /progressBarRangeInfo\s*=\s*ProgressBarRangeInfo\(interlude\.progress\(position\.value\),\s*0f\.\.1f\)/,
  'interlude must expose timed, determinate progress semantics');
assert.match(home, /height\(HomeInterludeRowHeight\)/, 'interlude must reserve layout space between lyrics');
assert.doesNotMatch(home, /for \(dot in -1\.\.1\)|val dotColor/, 'interlude dots must not be painted over lyrics');
assert.ok(!fs.existsSync('app/src/main/assets/home_lyrics.html'));
for (const test of ['LyricParserTest.kt', 'LyricClockTest.kt', 'LyricExporterTest.kt', 'HomeTranslationControllerTest.kt']) {
  assert.ok(fs.existsSync('app/src/test/kotlin/com/luoh/music/lrc/' + test));
}
console.log('PASS: Compose home, actionable lyric statuses, playback controls, preserved domain wiring and confirmed overlay state');
