package com.luoh.music.lrc.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.luoh.music.lrc.R
import java.time.Instant
import java.time.ZoneOffset

/**
 * Low-frequency GitHub Star support prompt policy.
 * Waits until the user has genuinely used the app across multiple days, snoozes for 30 days on "Later",
 * and stops automatically after at most 2 reminders or any permanent choice.
 */
internal object AppStarPromptPolicy {
    const val PREFS = "app_engagement"
    private const val KEY_FIRST_SEEN_AT = "first_seen_at"
    private const val KEY_LAUNCH_COUNT = "launch_count"
    private const val KEY_ACTIVE_DAYS = "active_days"
    private const val KEY_STARRED = "starred"
    private const val KEY_DISMISSED_FOREVER = "dismissed_forever"
    private const val KEY_REMIND_COUNT = "remind_count"
    private const val KEY_NEXT_PROMPT_AT = "next_prompt_at"

    const val DAY_MS = 24L * 60L * 60L * 1000L
    const val MIN_INSTALLED_MS = 5L * DAY_MS
    const val MIN_LAUNCHES = 5
    const val MIN_ACTIVE_DAYS = 3
    const val SNOOZE_MS = 30L * DAY_MS
    const val MAX_AUTO_REMINDERS = 2

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun dayKey(nowMs: Long): String =
        Instant.ofEpochMilli(nowMs).atZone(ZoneOffset.UTC).toLocalDate().toString()

    fun recordSession(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val store = prefs(context)
        val firstSeen = store.getLong(KEY_FIRST_SEEN_AT, 0L).takeIf { it > 0L && it <= nowMs } ?: nowMs
        val launches = store.getInt(KEY_LAUNCH_COUNT, 0) + 1
        val days = store.getString(KEY_ACTIVE_DAYS, "")
            .orEmpty()
            .split(',')
            .filter { it.isNotBlank() }
            .toMutableSet()
        days += dayKey(nowMs)
        val trimmedDays = days.sorted().takeLast(30).joinToString(",")
        store.edit()
            .putLong(KEY_FIRST_SEEN_AT, firstSeen)
            .putInt(KEY_LAUNCH_COUNT, launches)
            .putString(KEY_ACTIVE_DAYS, trimmedDays)
            .apply()
    }

    fun shouldPrompt(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val store = prefs(context)
        if (store.getBoolean(KEY_STARRED, false)) return false
        if (store.getBoolean(KEY_DISMISSED_FOREVER, false)) return false
        if (store.getInt(KEY_REMIND_COUNT, 0) >= MAX_AUTO_REMINDERS) return false
        val firstSeen = store.getLong(KEY_FIRST_SEEN_AT, 0L)
        if (firstSeen <= 0L || nowMs < firstSeen || nowMs - firstSeen < MIN_INSTALLED_MS) return false
        if (store.getInt(KEY_LAUNCH_COUNT, 0) < MIN_LAUNCHES) return false
        val activeDays = store.getString(KEY_ACTIVE_DAYS, "")
            .orEmpty()
            .split(',')
            .count { it.isNotBlank() }
        if (activeDays < MIN_ACTIVE_DAYS) return false
        val nextPromptAt = store.getLong(KEY_NEXT_PROMPT_AT, 0L)
        if (nextPromptAt > 0L && nowMs < nextPromptAt) return false
        return true
    }

    fun markStarred(context: Context) {
        prefs(context).edit().putBoolean(KEY_STARRED, true).apply()
    }

    fun markDismissedForever(context: Context) {
        prefs(context).edit().putBoolean(KEY_DISMISSED_FOREVER, true).apply()
    }

    fun snooze(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val store = prefs(context)
        val nextCount = store.getInt(KEY_REMIND_COUNT, 0) + 1
        store.edit()
            .putInt(KEY_REMIND_COUNT, nextCount)
            .putLong(KEY_NEXT_PROMPT_AT, nowMs + SNOOZE_MS)
            .apply()
    }
}

@Composable
internal fun AppStarPromptDialog(
    onStar: () -> Unit,
    onFeedback: () -> Unit,
    onLater: () -> Unit,
    onDontAskAgain: () -> Unit,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onLater,
        icon = {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(context.getString(R.string.support_star_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(context.getString(R.string.support_star_message))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onFeedback) {
                        Text(context.getString(R.string.send_feedback))
                    }
                    TextButton(onClick = onDontAskAgain) {
                        Text(context.getString(R.string.dont_ask_again))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onStar()
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(UpdateChecker.REPO_URL)))
                }.onFailure {
                    Toast.makeText(context, context.getString(R.string.could_not_open_this_page), Toast.LENGTH_SHORT).show()
                }
            }) {
                Text(context.getString(R.string.star_on_github))
            }
        },
        dismissButton = {
            TextButton(onClick = onLater) {
                Text(context.getString(R.string.later))
            }
        },
    )
}
