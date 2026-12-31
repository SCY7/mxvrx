package com.mxvrx.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.mxvrx.player.core.MediaRepository
import com.mxvrx.player.core.MxvRxNative
import com.mxvrx.player.core.SettingsStore
import com.mxvrx.player.core.UserSettings
import com.mxvrx.player.core.VideoFolder
import com.mxvrx.player.core.VideoHistoryEntry
import com.mxvrx.player.core.VideoItem
import com.mxvrx.player.ui.browser.BrowserScreen
import com.mxvrx.player.ui.browser.BrowserTab
import com.mxvrx.player.ui.player.PlayerScreen
import com.mxvrx.player.ui.theme.MxvRxTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var pendingExternalUri by mutableStateOf<Uri?>(null)
    private var hasMediaPermission by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMediaPermission = results.values.any { it }
    }

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        hasMediaPermission = checkMediaPermission()
        handleViewIntent(intent)

        val settingsStore = SettingsStore(this)
        val repository = MediaRepository(this)

        setContent {
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass
            val settings by settingsStore.settings.collectAsState(initial = UserSettings())
            val scope = rememberCoroutineScope()

            var folders by remember { mutableStateOf<List<VideoFolder>>(emptyList()) }
            var allVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
            var recentHistory by remember { mutableStateOf<List<VideoHistoryEntry>>(emptyList()) }
            var activeVideo by remember { mutableStateOf<VideoItem?>(null) }
            var activePlaylist by remember { mutableStateOf<List<VideoItem>>(emptyList()) }

            // Preserved browser state so exiting playback ALWAYS returns to the EXACT folder & scroll position!
            var activeTab by remember { mutableStateOf(BrowserTab.FOLDERS) }
            var selectedFolderPath by remember { mutableStateOf<String?>(null) }
            var searchQuery by remember { mutableStateOf("") }
            val folderListState = rememberLazyListState()
            val folderGridState = rememberLazyGridState()
            val videoGridState = rememberLazyGridState()
            val videoListState = rememberLazyListState()

            val refreshLibrary: () -> Unit = {
                scope.launch {
                    if (hasMediaPermission) {
                        val (f, v) = repository.loadLibrary(settings)
                        folders = f
                        allVideos = v
                    }
                    recentHistory = MxvRxNative.getRecentHistory(40)
                }
            }

            LaunchedEffect(
                hasMediaPermission,
                settings.newBadgeHours,
                settings.respectNoMedia,
                settings.showHiddenFiles,
                settings.hiddenFolders,
                settings.minVideoDurationSec,
                settings.minVideoSizeMb,
                settings.allowedExtensions
            ) { refreshLibrary() }

            LaunchedEffect(pendingExternalUri) {
                val uri = pendingExternalUri ?: return@LaunchedEffect
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
                val extItem = VideoItem(
                    id = uri.hashCode().toLong(),
                    uri = uri,
                    title = name.substringBeforeLast('.').ifBlank { name },
                    displayName = name,
                    filePath = "",
                    folderPath = "external",
                    folderName = "External",
                    durationMs = 0L,
                    sizeBytes = 0L,
                    width = 0,
                    height = 0,
                    mimeType = "video/*",
                    dateAddedSec = System.currentTimeMillis() / 1000L,
                    isNew = false,
                    badges = MxvRxNative.detectFormatBadges(name)
                )
                activeVideo = extItem
                activePlaylist = listOf(extItem)
                pendingExternalUri = null
            }

            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val resolvedDarkTheme = when (settings.themeMode) {
                com.mxvrx.player.core.ThemeMode.SYSTEM -> systemDark
                com.mxvrx.player.core.ThemeMode.DARK -> true
                com.mxvrx.player.core.ThemeMode.LIGHT -> false
            }

            MxvRxTheme(
                themeId = settings.themeId,
                darkTheme = if (activeVideo != null && settings.alwaysDarkPlayer) true else resolvedDarkTheme,
                amoledDark = settings.amoledDark
            ) {
                val current = activeVideo
                if (current != null) {
                    PlayerScreen(
                        video = current,
                        playlist = activePlaylist,
                        settings = settings,
                        onSettingsUpdate = { transform -> scope.launch { settingsStore.update(transform) } },
                        onExit = {
                            activeVideo = null
                            recentHistory = MxvRxNative.getRecentHistory(40)
                        },
                        onSwitchVideo = { next -> activeVideo = next }
                    )
                } else {
                    BrowserScreen(
                        widthSizeClass = widthSizeClass,
                        folders = folders,
                        allVideos = allVideos,
                        recentHistory = recentHistory,
                        hasPermission = hasMediaPermission,
                        settings = settings,
                        activeTab = activeTab,
                        selectedFolderPath = selectedFolderPath,
                        searchQuery = searchQuery,
                        folderListState = folderListState,
                        folderGridState = folderGridState,
                        videoGridState = videoGridState,
                        videoListState = videoListState,
                        onActiveTabChange = { activeTab = it },
                        onSelectedFolderPathChange = { selectedFolderPath = it },
                        onSearchQueryChange = { searchQuery = it },
                        onRequestPermission = { requestMediaPermission() },
                        onRefresh = refreshLibrary,
                        onSettingsUpdate = { transform -> scope.launch { settingsStore.update(transform) } },
                        onSettingsReplaceAll = { restored -> scope.launch { settingsStore.replaceAll(restored) } },
                        onPlayVideo = { video, list, forceRestart ->
                            if (forceRestart) {
                                MxvRxNative.saveProgress(video.uri.toString(), video.displayName, 0L, video.durationMs)
                            }
                            activePlaylist = list
                            activeVideo = video
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleViewIntent(intent)
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            pendingExternalUri = intent.data
        }
    }

    private fun checkMediaPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                == PackageManager.PERMISSION_GRANTED
            ) {
                return true
            }
        }
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestMediaPermission() {
        val perms = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(perms)
    }
}
