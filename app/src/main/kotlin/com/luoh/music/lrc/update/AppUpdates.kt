package com.luoh.music.lrc.update

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.luoh.music.lrc.R
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Request and dialog state survive rotation; cooldowns survive app restarts. */
class AppUpdateModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val preferences = application.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
    private val packageInfo = runCatching {
        application.packageManager.getPackageInfo(application.packageName, 0)
    }.getOrNull()
    val currentVersion: String = packageInfo?.versionName.orEmpty()
    val installedAtMs: Long = packageInfo?.lastUpdateTime ?: 0L
    val stable = UpdateChecker.stableVersion(currentVersion) != null
    val nightly = UpdateChecker.isNightly(currentVersion)
    val canCheckUpdates = stable || nightly
    var checking by mutableStateOf(false)
        private set
    var release by mutableStateOf<UpdateChecker.Release?>(null)
        private set
    var showStarPrompt by mutableStateOf(false)
        private set
    var showFeedbackPrompt by mutableStateOf(false)
        private set
    var showFeedbackDialog by mutableStateOf(false)
        private set
    private var request: Deferred<Result<UpdateChecker.Release>>? = null
    private var sessionEvaluated = false
    private var updateShownThisSession = false

    fun onHostResumed() {
        val firstResume = !sessionEvaluated
        if (firstResume) {
            sessionEvaluated = true
            AppStarPromptPolicy.recordSession(appContext)
        }
        checkAutomatically()
        if (firstResume && release == null && !updateShownThisSession) {
            when {
                AppStarPromptPolicy.shouldPrompt(appContext) -> {
                    AppStarPromptPolicy.markPromptShown(appContext)
                    showStarPrompt = true
                }
                AppFeedbackPromptPolicy.shouldPrompt(appContext) -> {
                    AppFeedbackPromptPolicy.markPromptShown(appContext)
                    showFeedbackPrompt = true
                }
            }
        }
    }

    fun checkAutomatically() {
        if (!canCheckUpdates || release != null || request?.isActive == true) return
        val now = System.currentTimeMillis()
        val lastCheck = preferences.getLong("last_check_at", 0L)
        val due = preferences.getString("checked_version", null) != currentVersion ||
            lastCheck == 0L || now < lastCheck || now - lastCheck >= DAY_MS
        if (!due) {
            offerCached()
            return
        }
        val pending = requestLatest()
        viewModelScope.launch {
            pending.await()
            offerCached()
        }
    }

    suspend fun checkManually(): Result<UpdateChecker.Release> {
        val pending = requestLatest()
        // Leaving the settings page must not discard a completed update check.
        return viewModelScope.async {
            pending.await().onSuccess { offer(it, force = true) }
        }.await()
    }

    private fun requestLatest(): Deferred<Result<UpdateChecker.Release>> {
        request?.takeIf { it.isActive }?.let { return it }
        checking = true
        // Record attempts too, so offline launches do not repeatedly request GitHub.
        preferences.edit()
            .putLong("last_check_at", System.currentTimeMillis())
            .putString("checked_version", currentVersion)
            .apply()
        return viewModelScope.async {
            try {
                UpdateChecker.fetchLatestFor(currentVersion).onSuccess { latest ->
                    val cached = JSONObject()
                        .put("tag", latest.tag)
                        .put("version", latest.version)
                        .put("page", latest.pageUrl)
                        .put("summary", latest.summary)
                        .put("nightly", latest.nightly)
                        .put("published_at_ms", latest.publishedAtMs)
                    preferences.edit().putString("latest_release", cached.toString()).apply()
                }
            } finally {
                checking = false
            }
        }.also { request = it }
    }

    private fun offerCached() {
        val latest = runCatching {
            val cached = JSONObject(preferences.getString("latest_release", null) ?: return)
            UpdateChecker.Release(
                tag = cached.getString("tag"),
                version = cached.getString("version"),
                pageUrl = cached.getString("page"),
                summary = cached.getString("summary"),
                nightly = cached.optBoolean("nightly", false),
                publishedAtMs = cached.optLong("published_at_ms", 0L),
            )
        }.getOrNull() ?: return
        offer(latest)
    }

    private fun offer(latest: UpdateChecker.Release, force: Boolean = false) {
        if (!UpdateChecker.isUpdateAvailable(latest, currentVersion, installedAtMs)) return
        if (!force && preferences.getString("ignored_version", null) == latest.version) return
        val remaining = preferences.getLong("remind_at", 0L) - System.currentTimeMillis()
        // A clock correction must not suppress reminders indefinitely.
        if (!force && remaining in 1..SNOOZE_MS) return
        showStarPrompt = false
        showFeedbackPrompt = false
        updateShownThisSession = true
        release = latest
    }

    fun markShown() {
        preferences.edit().putLong("remind_at", System.currentTimeMillis() + SNOOZE_MS).apply()
    }

    fun later() {
        markShown()
        release = null
    }

    fun ignoreCurrentRelease() {
        val version = release?.version
        if (!version.isNullOrBlank()) {
            preferences.edit().putString("ignored_version", version).apply()
        }
        release = null
    }

    fun acceptStarPrompt() {
        AppStarPromptPolicy.markStarred(appContext)
        showStarPrompt = false
    }

    fun snoozeStarPrompt() {
        AppStarPromptPolicy.snooze(appContext)
        showStarPrompt = false
    }

    fun dismissStarPromptForever() {
        AppStarPromptPolicy.markDismissedForever(appContext)
        showStarPrompt = false
    }

    fun openFeedbackFromStarPrompt() {
        AppStarPromptPolicy.snooze(appContext)
        showStarPrompt = false
        showFeedbackDialog = true
    }

    fun openFeedbackFromPrompt() {
        AppFeedbackPromptPolicy.snooze(appContext)
        showFeedbackPrompt = false
        showFeedbackDialog = true
    }

    fun snoozeFeedbackPrompt() {
        AppFeedbackPromptPolicy.snooze(appContext)
        showFeedbackPrompt = false
    }

    fun dismissFeedbackPromptForever() {
        AppFeedbackPromptPolicy.markDismissedForever(appContext)
        showFeedbackPrompt = false
    }

    fun closeFeedbackDialog() {
        showFeedbackDialog = false
    }

    private companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
        const val SNOOZE_MS = 3L * DAY_MS
    }
}

internal val LocalAppUpdates = staticCompositionLocalOf<AppUpdateModel?> { null }

@Composable
internal fun rememberAppUpdateModel(): AppUpdateModel {
    val activity = LocalContext.current as ComponentActivity
    return remember(activity) { ViewModelProvider(activity)[AppUpdateModel::class.java] }
}

@Composable
internal fun AppUpdateHost(content: @Composable () -> Unit) {
    val model = rememberAppUpdateModel()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(model, resumed) {
        if (resumed) model.onHostResumed()
    }
    CompositionLocalProvider(LocalAppUpdates provides model) {
        content()
        if (resumed) {
            AppUpdateDialog(model)
            if (model.release == null && model.showStarPrompt) {
                AppStarPromptDialog(
                    onStar = model::acceptStarPrompt,
                    onFeedback = model::openFeedbackFromStarPrompt,
                    onLater = model::snoozeStarPrompt,
                    onDontAskAgain = model::dismissStarPromptForever,
                )
            } else if (model.release == null && model.showFeedbackPrompt) {
                AppFeedbackPromptDialog(
                    onWriteFeedback = model::openFeedbackFromPrompt,
                    onLater = model::snoozeFeedbackPrompt,
                    onDontAskAgain = model::dismissFeedbackPromptForever,
                )
            }
            if (model.showFeedbackDialog) {
                FeedbackDialog(onDismiss = model::closeFeedbackDialog)
            }
        }
    }
}

@Composable
internal fun AppUpdateDialog(model: AppUpdateModel) {
    val update = model.release ?: return
    val context = LocalContext.current
    LaunchedEffect(model, update.version) { model.markShown() }
    val title = if (update.nightly) {
        context.getString(R.string.new_nightly_available, update.version)
    } else {
        context.getString(R.string.new_version_available, update.version)
    }
    AlertDialog(
        onDismissRequest = model::later,
        title = { Text(title) },
        text = { Text(update.summary.ifBlank { context.getString(R.string.release_summary_fallback) }) },
        confirmButton = {
            TextButton(onClick = {
                model.later()
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.pageUrl))) }
                    .onFailure { Toast.makeText(context, context.getString(R.string.could_not_open_the_download_page), Toast.LENGTH_SHORT).show() }
            }) { Text(context.getString(R.string.open_download_page)) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = model::ignoreCurrentRelease) {
                    Text(context.getString(R.string.ignore_this_version))
                }
                TextButton(onClick = model::later) {
                    Text(context.getString(R.string.update_later))
                }
            }
        },
    )
}
