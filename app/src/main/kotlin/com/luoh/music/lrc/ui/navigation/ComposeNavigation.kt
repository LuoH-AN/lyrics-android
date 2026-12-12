package com.luoh.music.lrc.ui.navigation

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.luoh.music.lrc.R
import com.luoh.music.lrc.diagnostics.UsageAnalytics
import com.luoh.music.lrc.ui.agora.*
import com.luoh.music.lrc.ui.icons.filled.*
import com.luoh.music.lrc.ui.library.LibraryDestination
import com.luoh.music.lrc.ui.settings.SettingsCategoryContent
import com.luoh.music.lrc.ui.theme.LyricsComposeTheme
import com.luoh.music.lrc.update.AppUpdateHost

/** Business destinations are independent of Activity, XML and animation ownership. */
data class ComposeRoute(
    val kind: String,
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val category: String = "",
)

class ComposeNavigator(saved: Bundle? = null, initial: ComposeRoute? = null) {
    private val stack = mutableStateListOf<ComposeRoute>()
    var isOpen by mutableStateOf(false); private set
    var forward by mutableStateOf(true); private set
    var wide by mutableStateOf(false)
    var onPresentationChanged: (Boolean) -> Unit = {}
    val route: ComposeRoute get() = stack.lastOrNull() ?: ComposeRoute("settings")
    val settingsSession: Boolean get() = stack.firstOrNull()?.kind in listOf("settings", "category")
    var selectedCategory by mutableStateOf("home"); private set
    private var retention by mutableStateOf(SettingsScrollRetention())

    init {
        val entries = saved?.getParcelableArrayList<Bundle>("routes")
        entries?.forEach { stack += ComposeRoute(it.getString("kind").orEmpty(),it.getString("id").orEmpty(),it.getString("title").orEmpty(),it.getString("artist").orEmpty(),it.getString("category").orEmpty()) }
        isOpen = saved?.getBoolean("open") == true
        selectedCategory = saved?.getString("selected") ?: "home"
        if (stack.isEmpty() && initial != null) { stack += initial; isOpen = true; if(initial.kind == "category") selectedCategory=initial.category }
        if (isOpen) UsageAnalytics.screen(route.kind, route.category)
    }
    fun navigate(destination: ComposeRoute) {
        if (!isOpen || route != destination || (wide && selectedCategory != destination.category)) {
            UsageAnalytics.screen(destination.kind, destination.category)
        }
        if (!isOpen) {
            stack.clear(); stack += destination; retention = SettingsScrollRetention()
            selectedCategory = destination.category.ifBlank { "home" }
            forward = true; isOpen = true; onPresentationChanged(true)
        } else if (wide && settingsSession && destination.kind == "category") {
            selectedCategory = destination.category
            while(stack.size > 1) stack.removeAt(stack.lastIndex)
        } else if (route != destination) {
            forward = true; stack += destination
            if(destination.kind == "category") selectedCategory=destination.category
        }
    }
    fun open(intent: Intent): Boolean = routeForIntent(intent)?.let { navigate(it); true } ?: false
    fun back() {
        if (!isOpen) return
        if (stack.size > 1) { forward = false; stack.removeAt(stack.lastIndex) } else dismiss()
    }
    fun dismiss() { if(isOpen) { isOpen = false; onPresentationChanged(false) } }
    fun onExitFinished() { if (!isOpen) stack.clear() }
    fun saveState() = Bundle().apply {
        putBoolean("open", isOpen);putString("selected",selectedCategory)
        putParcelableArrayList("routes",ArrayList(stack.map { r -> Bundle().apply { putString("kind",r.kind);putString("id",r.id);putString("title",r.title);putString("artist",r.artist);putString("category",r.category) } }))
    }
    @Composable internal fun Content() {
        CompositionLocalProvider(LocalSettingsScrollRetention provides retention, LocalSettingsScrollRetentionActive provides isOpen) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val useTwoPane = maxWidth >= 840.dp && settingsSession
                SideEffect { wide = useTwoPane }
                BackHandler(isOpen) {
                    if(useTwoPane && route.kind in listOf("settings","category")) dismiss() else back()
                }
                if(useTwoPane) SettingsTwoPane(this@ComposeNavigator) else {
                    GuardedAnimatedContent(route,forward) { destination -> Destination(destination,::navigate,::back) }
                }
            }
        }
    }
}

internal fun routeForIntent(intent: Intent): ComposeRoute? = when(intent.component?.className?.substringAfterLast('.')) {
    "SettingsActivity" -> intent.getStringExtra("settings_section")?.let { ComposeRoute("category",category=it.lowercase(java.util.Locale.ROOT)) } ?: ComposeRoute("settings")
    "TranslationSettingsActivity" -> ComposeRoute("translation")
    "ApiProfileManagerActivity" -> ComposeRoute("profiles")
    "LyricOffsetMemoryActivity" -> ComposeRoute("offsets")
    "LyricSourceManagerActivity" -> ComposeRoute("sources",id=intent.getStringExtra("source_key").orEmpty(),category=intent.getStringExtra("source_query").orEmpty())
    "PrivacyActivity" -> ComposeRoute("privacy")
    "CustomLyricsManagerActivity" -> ComposeRoute("custom")
    "CustomLyricsEditActivity" -> ComposeRoute(if(intent.getBooleanExtra("edit_cached_lyrics",false)) "cached-editor" else "editor",id=intent.getStringExtra("custom_lyrics_id").orEmpty(),title=intent.getStringExtra("custom_lyrics_title").orEmpty(),artist=intent.getStringExtra("custom_lyrics_artist").orEmpty())
    else -> null
}

private data class SettingsCategory(
    val key: String,
    @StringRes val title: Int,
    @StringRes val summary: Int,
    val icon: ImageVector,
)

private data class SettingsCategoryGroup(
    val key: String,
    @StringRes val title: Int,
    val categories: List<SettingsCategory>,
)

private val categoryGroups = listOf(
    SettingsCategoryGroup(
        key = "display",
        title = R.string.settings_group_display,
        categories = listOf(
            SettingsCategory("home", R.string.home_screen_lyrics, R.string.settings_home_summary, Icons.Default.MusicNote),
            SettingsCategory("motion", R.string.scrolling_animation, R.string.settings_motion_summary, Icons.Default.Animation),
            SettingsCategory("overlay", R.string.lyrics_overlay_appearance, R.string.settings_overlay_summary, Icons.Default.PictureInPicture),
        ),
    ),
    SettingsCategoryGroup(
        key = "lyrics",
        title = R.string.settings_group_lyrics,
        categories = listOf(
            SettingsCategory("lyrics", R.string.lyrics_and_translation, R.string.settings_lyrics_summary, Icons.Default.Translate),
            SettingsCategory("sync", R.string.lyrics_sync, R.string.settings_sync_summary, Icons.Default.Sync),
        ),
    ),
    SettingsCategoryGroup(
        key = "app",
        title = R.string.settings_group_app,
        categories = listOf(
            SettingsCategory("access", R.string.permissions_and_controls, R.string.settings_permissions_summary, Icons.Default.Security),
            SettingsCategory("appearance", R.string.app_appearance, R.string.settings_appearance_summary, Icons.Default.Palette),
            SettingsCategory("about", R.string.about, R.string.settings_about_summary, Icons.Default.Info),
        ),
    ),
)

@Composable
private fun Destination(route:ComposeRoute,onNavigate:(ComposeRoute)->Unit,onBack:()->Unit) {
    val context = LocalContext.current
    when(route.kind) {
        "settings" -> CollapsingSettingsScaffold(context.getString(R.string.settings),onBack) {
            categoryGroups.forEach { group ->
                SettingsGroup(
                    title = context.getString(group.title),
                    items = group.categories.map { category ->
                        {
                            CategoryRow(
                                category = category,
                                modifier = Modifier.clickable { onNavigate(ComposeRoute("category", category = category.key)) },
                            )
                        }
                    },
                )
            }
        }
        "category" -> SettingsCategoryContent(route.category,onNavigate,onBack)
        else -> LibraryDestination(route,onNavigate,onBack)
    }
}

@Composable
private fun CategoryRow(category:SettingsCategory,modifier:Modifier = Modifier,selected:Boolean=false) {
    val color by animateColorAsState(if(selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface, tween(250),label="settingsSelection")
    Surface(color=color,modifier=modifier.fillMaxWidth(),shape=RoundedCornerShape(24.dp)) {
        SettingsItem(
            headlineContent = { Text(stringResource(category.title)) },
            supportingContent = { Text(stringResource(category.summary)) },
            leadingContent = {
                Icon(
                    imageVector = category.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            },
            trailingContent = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            },
        )
    }
}

@Composable
private fun SettingsTwoPane(navigator:ComposeNavigator) {
    val context = LocalContext.current
    val listState=rememberSettingsLazyListState()
    val parentPath=LocalSettingsScrollPath.current
    val parentActive=LocalSettingsScrollRetentionActive.current
    Row(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.width(380.dp).fillMaxHeight().clip(RoundedCornerShape(topEnd=24.dp,bottomEnd=24.dp)).background(MaterialTheme.colorScheme.background)) {
            Row(Modifier.fillMaxWidth().padding(start=16.dp,end=20.dp,top=WindowInsets.statusBars.asPaddingValues().calculateTopPadding()+8.dp,bottom=4.dp),verticalAlignment=Alignment.CenterVertically) {
                CircularBackButton(navigator::dismiss,contentDescription=context.getString(R.string.back))
                Spacer(Modifier.width(14.dp));Text(context.getString(R.string.settings),style=MaterialTheme.typography.headlineSmall)
            }
            LazyColumn(state=listState,contentPadding=PaddingValues(start=12.dp,end=12.dp,bottom=12.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                categoryGroups.forEachIndexed { index, group ->
                    item(key = "group:${group.key}") {
                        Text(
                            text = stringResource(group.title),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 14.dp, top = if (index == 0) 2.dp else 6.dp, bottom = 1.dp),
                        )
                    }
                    items(group.categories, key = { it.key }) { category ->
                        SettingsNavigationItem(category, navigator.selectedCategory == category.key) {
                            navigator.navigate(ComposeRoute("category", category = category.key))
                        }
                    }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal=16.dp),contentAlignment=Alignment.TopCenter) {
            Box(Modifier.fillMaxHeight().widthIn(max=840.dp).fillMaxWidth().clipToBounds()) {
                Crossfade(navigator.selectedCategory,animationSpec=tween(250),label="settingsCategory") { category ->
                    val active=parentActive && category==navigator.selectedCategory
                    CompositionLocalProvider(LocalSettingsScrollPath provides (parentPath+category),LocalSettingsScrollRetentionActive provides active) {
                        val paneRoute=if(navigator.route.kind in listOf("settings","category")) ComposeRoute("category",category=category) else navigator.route
                        GuardedAnimatedContent(paneRoute,navigator.forward) { destination ->
                            CompositionLocalProvider(LocalSettingsPaneBackButtonVisible provides (destination.kind!="category")) {
                                Destination(destination,navigator::navigate,navigator::back)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsNavigationItem(
    category: SettingsCategory,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = 250),
        label = "settingsNavigationContainer",
    )
    val primaryContentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = tween(durationMillis = 250),
        label = "settingsNavigationPrimaryContent",
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(durationMillis = 250),
        label = "settingsNavigationIcon",
    )
    val supportingContentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 250),
        label = "settingsNavigationSupportingContent",
    )
    Surface(
        color = containerColor,
        shape = shape,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(imageVector=category.icon,contentDescription=null,modifier=Modifier.size(19.dp),tint=iconColor)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(category.title),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = primaryContentColor,
                    maxLines = 1,
                )
                Text(
                    text = stringResource(category.summary),
                    style = MaterialTheme.typography.labelSmall,
                    color = supportingContentColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/** External Android entry points share the same Compose navigation and theme. */
open class ComposeNavigationActivity : ComponentActivity() {
    private lateinit var navigator:ComposeNavigator
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState);enableEdgeToEdge()
        navigator=ComposeNavigator(savedInstanceState?.getBundle("navigation"),routeForIntent(intent) ?: ComposeRoute("settings"))
        setContent {
            LyricsComposeTheme {
                AppUpdateHost {
                    Surface(Modifier.fillMaxSize().preferredFrameRate(FrameRateCategory.High),color=MaterialTheme.colorScheme.background) {
                        SettingsOverlayHost(navigator.isOpen,navigator::dismiss,onExitFinished={navigator.onExitFinished();if(!navigator.isOpen) finish()}) { navigator.Content() }
                    }
                }
            }
        }
    }
    override fun startActivity(intent:Intent) { if(!::navigator.isInitialized || !navigator.open(intent)) super.startActivity(intent) }
    override fun onSaveInstanceState(outState:Bundle) { outState.putBundle("navigation",navigator.saveState());super.onSaveInstanceState(outState) }
}
