package com.luoh.music.lrc

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.luoh.music.lrc.ui.home.HomeLyricsPrefs
import com.luoh.music.lrc.ui.home.buildPetalPath
import com.luoh.music.lrc.ui.home.buildRoundedRectClockwisePath
import com.luoh.music.lrc.ui.home.homeCoverClipShape
import com.luoh.music.lrc.update.AppStarPromptPolicy
import com.luoh.music.lrc.update.FeedbackCategory
import com.luoh.music.lrc.update.FeedbackSubmitter
import com.luoh.music.lrc.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppUpdatesAndFeedbackTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun resetPrefs() {
        context.getSharedPreferences(AppStarPromptPolicy.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences(HomeLyricsPrefs.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun nightlyAndStableReleaseParsingAndComparisonWorkAccurately() {
        assertTrue(UpdateChecker.isNightly("7c501c1"))
        assertFalse(UpdateChecker.isNightly("1.4.6"))
        assertEquals("7c501c1", UpdateChecker.nightlyCommit("7C501C1e2d81a8"))
        assertNull(UpdateChecker.nightlyCommit("not-a-hash"))

        val nightlyJson = """
            {
              "tag_name": "nightly",
              "name": "桌面歌词 Nightly ab12cd3",
              "target_commitish": "main",
              "html_url": "https://github.com/LuoH-AN/lyrics-android/releases/tag/nightly",
              "published_at": "2026-12-20T12:00:00Z",
              "body": "默认分支的 Nightly 构建。",
              "assets": [
                { "name": "lyrics-android-nightly-ab12cd3-arm64-v8a.apk" }
              ]
            }
        """.trimIndent()
        val parsed = UpdateChecker.parseReleaseJson(nightlyJson, nightly = true)
        assertTrue(parsed.nightly)
        assertEquals("ab12cd3", parsed.version)
        assertTrue(parsed.publishedAtMs > 0L)

        // Newer published nightly triggers an update for an older commit.
        assertTrue(UpdateChecker.isUpdateAvailable(parsed, "7c501c1", installedAtMs = parsed.publishedAtMs - 60_000L))
        // Identical commit does not prompt.
        assertFalse(UpdateChecker.isUpdateAvailable(parsed, "ab12cd3", installedAtMs = parsed.publishedAtMs - 60_000L))
        // A locally installed newer feature-branch nightly must not be prompted to downgrade.
        assertFalse(UpdateChecker.isUpdateAvailable(parsed, "9f8e7d6", installedAtMs = parsed.publishedAtMs + 60_000L))

        val stableRelease = UpdateChecker.Release("v1.5.0", "1.5.0", UpdateChecker.RELEASES_LATEST_URL, "Highlights")
        assertTrue(UpdateChecker.isUpdateAvailable(stableRelease, "1.4.6"))
        assertFalse(UpdateChecker.isUpdateAvailable(stableRelease, "1.5.0"))
    }

    @Test fun starPromptPolicyRespectsFrequencyCooldownAndPermanentChoices() {
        val day = AppStarPromptPolicy.DAY_MS
        val t0 = 1_760_000_000_000L

        // Fresh install should never prompt immediately.
        AppStarPromptPolicy.recordSession(context, t0)
        assertFalse(AppStarPromptPolicy.shouldPrompt(context, t0))

        // Still under 5 days / 3 active days / 5 launches -> do not prompt.
        AppStarPromptPolicy.recordSession(context, t0 + 1 * day)
        AppStarPromptPolicy.recordSession(context, t0 + 2 * day)
        AppStarPromptPolicy.recordSession(context, t0 + 3 * day)
        assertFalse(AppStarPromptPolicy.shouldPrompt(context, t0 + 3 * day))

        // Reaches >= 5 days, >= 3 active days, >= 5 launches -> eligible once.
        val t5 = t0 + 5 * day
        AppStarPromptPolicy.recordSession(context, t5)
        assertTrue(AppStarPromptPolicy.shouldPrompt(context, t5))

        // First "Later" snoozes for 30 days.
        AppStarPromptPolicy.snooze(context, t5)
        assertFalse(AppStarPromptPolicy.shouldPrompt(context, t5 + 29 * day))
        assertTrue(AppStarPromptPolicy.shouldPrompt(context, t5 + 31 * day))

        // Second "Later" hits MAX_AUTO_REMINDERS -> stops auto-prompting permanently.
        AppStarPromptPolicy.snooze(context, t5 + 31 * day)
        assertFalse(AppStarPromptPolicy.shouldPrompt(context, t5 + 120 * day))

        // Marking starred immediately suppresses forever.
        context.getSharedPreferences(AppStarPromptPolicy.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        for (offset in 0L..5L) AppStarPromptPolicy.recordSession(context, t0 + offset * day)
        assertTrue(AppStarPromptPolicy.shouldPrompt(context, t0 + 5 * day))
        AppStarPromptPolicy.markStarred(context)
        assertFalse(AppStarPromptPolicy.shouldPrompt(context, t0 + 60 * day))

        // Marking "Don't ask again" suppresses forever.
        context.getSharedPreferences(AppStarPromptPolicy.PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        for (offset in 0L..5L) AppStarPromptPolicy.recordSession(context, t0 + offset * day)
        assertTrue(AppStarPromptPolicy.shouldPrompt(context, t0 + 5 * day))
        AppStarPromptPolicy.markDismissedForever(context)
        assertFalse(AppStarPromptPolicy.shouldPrompt(context, t0 + 60 * day))
    }

    @Test fun feedbackPayloadAndGitHubIssueUrlIncludeCleanStructuredDetails() {
        val payload = FeedbackSubmitter.buildPayload(
            category = FeedbackCategory.FEATURE,
            message = "  希望能自定义专辑封面形状  ",
            contact = "  user@example.com ",
            appVersion = "1.4.6",
        )
        assertEquals("event", payload.getString("type"))
        val inner = payload.getJSONObject("payload")
        assertEquals("user_feedback", inner.getString("name"))
        assertEquals("/feedback", inner.getString("url"))
        val data = inner.getJSONObject("data")
        assertEquals("feature", data.getString("category"))
        assertEquals("希望能自定义专辑封面形状", data.getString("message"))
        assertEquals("user@example.com", data.getString("contact"))
        assertEquals("1.4.6", data.getString("app_version"))

        val anonymous = FeedbackSubmitter.buildPayload(FeedbackCategory.BUG, "Crash on rotate", "   ", "7c501c1")
        assertFalse(anonymous.getJSONObject("payload").getJSONObject("data").has("contact"))

        val issueUrl = FeedbackSubmitter.buildGitHubIssueUrl(
            category = FeedbackCategory.LYRICS,
            message = "某首歌时间轴偏移",
            appVersion = "1.4.6",
            androidVersion = "15",
        )
        assertTrue(issueUrl.startsWith("${UpdateChecker.ISSUES_NEW_URL}?title="))
        assertTrue(issueUrl.contains("1.4.6"))
    }

    @Test fun coverShapePreferencePersistsNormalizesAndBuildsValidGeometry() {
        assertEquals(HomeLyricsPrefs.COVER_SHAPE_CIRCLE, HomeLyricsPrefs.coverShape(context))
        for (shape in listOf(
            HomeLyricsPrefs.COVER_SHAPE_CIRCLE,
            HomeLyricsPrefs.COVER_SHAPE_ROUNDED,
            HomeLyricsPrefs.COVER_SHAPE_SQUARE,
            HomeLyricsPrefs.COVER_SHAPE_PETAL,
        )) {
            HomeLyricsPrefs.saveCoverShape(context, shape)
            assertEquals(shape, HomeLyricsPrefs.coverShape(context))
            assertNotNull(homeCoverClipShape(shape))
        }
        HomeLyricsPrefs.saveCoverShape(context, "unknown_shape")
        assertEquals(HomeLyricsPrefs.COVER_SHAPE_CIRCLE, HomeLyricsPrefs.coverShape(context))

        assertFalse(buildRoundedRectClockwisePath(56f, 56f, 2f, 12f).isEmpty)
        assertFalse(buildPetalPath(56f, 56f, 2f).isEmpty)
    }
}
