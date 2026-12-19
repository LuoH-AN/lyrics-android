package com.luoh.music.lrc.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.luoh.music.lrc.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

internal enum class FeedbackCategory(val id: String, @StringRes val labelRes: Int, val issuePrefix: String) {
    FEATURE("feature", R.string.feedback_category_feature, "[Feature]"),
    BUG("bug", R.string.feedback_category_bug, "[Bug]"),
    LYRICS("lyrics", R.string.feedback_category_lyrics, "[Lyrics]"),
    OTHER("other", R.string.feedback_category_other, "[Feedback]"),
}

internal object FeedbackSubmitter {
    private const val ENDPOINT = "https://umi.luoh.org/api/send"
    private const val WEBSITE_ID = "c8a3563b-bf82-40c0-8352-de5438f4c653"
    private const val HOSTNAME = "lyrics-android.local"
    const val MAX_MESSAGE_LENGTH = 500
    const val MAX_CONTACT_LENGTH = 80

    fun currentAppVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrDefault("unknown").ifBlank { "unknown" }

    fun buildGitHubIssueUrl(
        category: FeedbackCategory,
        message: String,
        appVersion: String,
        androidVersion: String = Build.VERSION.RELEASE ?: "",
    ): String {
        val cleanMessage = message.trim().take(MAX_MESSAGE_LENGTH)
        val firstLine = cleanMessage.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().take(60)
        val title = if (firstLine.isNotBlank()) "${category.issuePrefix} $firstLine" else "${category.issuePrefix} "
        val body = buildString {
            if (cleanMessage.isNotBlank()) {
                append(cleanMessage)
                append("\n\n")
            }
            append("---\n")
            append("- App version: ").append(appVersion).append('\n')
            if (androidVersion.isNotBlank()) {
                append("- Android: ").append(androidVersion).append(" (API ").append(Build.VERSION.SDK_INT).append(")\n")
            }
        }
        val encodedTitle = URLEncoder.encode(title, "UTF-8")
        val encodedBody = URLEncoder.encode(body, "UTF-8")
        return "${UpdateChecker.ISSUES_NEW_URL}?title=$encodedTitle&body=$encodedBody"
    }

    internal fun buildPayload(
        category: FeedbackCategory,
        message: String,
        contact: String,
        appVersion: String,
    ): JSONObject {
        val cleanMessage = message.trim().take(MAX_MESSAGE_LENGTH)
        val cleanContact = contact.trim().take(MAX_CONTACT_LENGTH)
        val data = JSONObject()
            .put("category", category.id)
            .put("message", cleanMessage)
            .put("app_version", appVersion)
            .put("android_api", Build.VERSION.SDK_INT)
            .put("android_version", Build.VERSION.RELEASE.orEmpty().take(64))
            .put("device_brand", Build.BRAND.orEmpty().take(80))
            .put("device_model", Build.MODEL.orEmpty().take(120))
        if (cleanContact.isNotBlank()) {
            data.put("contact", cleanContact)
        }
        val payload = JSONObject()
            .put("website", WEBSITE_ID)
            .put("hostname", HOSTNAME)
            .put("url", "/feedback")
            .put("title", "桌面歌词 Android 反馈")
            .put("language", Locale.getDefault().toLanguageTag())
            .put("name", "user_feedback")
            .put("tag", "feedback")
            .put("data", data)
        return JSONObject()
            .put("type", "event")
            .put("payload", payload)
    }

    suspend fun submit(
        context: Context,
        category: FeedbackCategory,
        message: String,
        contact: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanMessage = message.trim()
        if (cleanMessage.isEmpty()) return@withContext Result.failure(IllegalArgumentException("Empty feedback"))
        val appVersion = currentAppVersion(context)
        val body = buildPayload(category, cleanMessage, contact, appVersion).toString()
        runCatching {
            val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 8_000
                instanceFollowRedirects = false
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}) " +
                        "AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36 LyricsAndroid/$appVersion",
                )
                setRequestProperty("x-umami-website-id", WEBSITE_ID)
                setRequestProperty("x-umami-hostname", HOSTNAME)
            }
            try {
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                if (code !in 200..299) {
                    error("Feedback endpoint returned HTTP $code")
                }
            } finally {
                connection.disconnect()
            }
        }.onFailure { if (it is CancellationException) throw it }
    }
}

@Composable
internal fun FeedbackDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var category by rememberSaveable { mutableStateOf(FeedbackCategory.FEATURE) }
    var message by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }

    val trimmed = message.trim()
    val appVersion = remember(context) { FeedbackSubmitter.currentAppVersion(context) }

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = { Text(context.getString(R.string.send_feedback)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FeedbackCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { if (!submitting) category = item },
                            label = { Text(context.getString(item.labelRes)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it.take(FeedbackSubmitter.MAX_MESSAGE_LENGTH) },
                    enabled = !submitting,
                    placeholder = { Text(context.getString(R.string.feedback_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    supportingText = {
                        Text("${message.length}/${FeedbackSubmitter.MAX_MESSAGE_LENGTH}")
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = contact,
                    onValueChange = { contact = it.take(FeedbackSubmitter.MAX_CONTACT_LENGTH) },
                    enabled = !submitting,
                    singleLine = true,
                    placeholder = { Text(context.getString(R.string.feedback_contact_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = context.getString(R.string.feedback_footer_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = trimmed.isNotEmpty() && !submitting,
                onClick = {
                    submitting = true
                    scope.launch {
                        val result = FeedbackSubmitter.submit(context, category, trimmed, contact)
                        submitting = false
                        result.onSuccess {
                            AppFeedbackPromptPolicy.markSubmitted(context)
                            Toast.makeText(context, context.getString(R.string.feedback_submitted), Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }.onFailure {
                            Toast.makeText(context, context.getString(R.string.feedback_submit_failed), Toast.LENGTH_LONG).show()
                        }
                    }
                },
            ) {
                Text(
                    if (submitting) context.getString(R.string.feedback_submitting)
                    else context.getString(R.string.feedback_submit),
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    enabled = !submitting,
                    onClick = {
                        val url = FeedbackSubmitter.buildGitHubIssueUrl(category, trimmed, appVersion)
                        runCatching {
                            AppFeedbackPromptPolicy.markSubmitted(context)
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            onDismiss()
                        }.onFailure {
                            Toast.makeText(context, context.getString(R.string.could_not_open_this_page), Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text(context.getString(R.string.feedback_open_github))
                }
                TextButton(enabled = !submitting, onClick = onDismiss) {
                    Text(context.getString(R.string.cancel))
                }
            }
        },
    )
}
