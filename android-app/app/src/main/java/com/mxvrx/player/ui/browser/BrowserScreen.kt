package com.mxvrx.player.ui.browser

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import coil.request.videoFramePercent
import coil.size.Precision
import com.mxvrx.player.core.BreadcrumbCrumb
import com.mxvrx.player.core.FabAction
import com.mxvrx.player.core.FileOperations
import com.mxvrx.player.core.FolderSortOrder
import com.mxvrx.player.core.FolderTreeBuilder
import com.mxvrx.player.core.MediaRepository
import com.mxvrx.player.core.MxvRxNative
import com.mxvrx.player.core.NestedFolderNode
import com.mxvrx.player.core.PlaylistEntry
import com.mxvrx.player.core.SortOrder
import com.mxvrx.player.core.UserSettings
import com.mxvrx.player.core.VideoFolder
import com.mxvrx.player.core.VideoHistoryEntry
import com.mxvrx.player.core.VideoItem
import com.mxvrx.player.ui.theme.LiquidGlass
import com.mxvrx.player.ui.theme.liquidGlass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

enum class BrowserTab(val label: String) {
    FOLDERS("Folders"),
    VIDEOS("Videos"),
    HISTORY("Library"),
    SETTINGS("Settings")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun BrowserScreen(
    widthSizeClass: WindowWidthSizeClass,
    folders: List<VideoFolder>,
    allVideos: List<VideoItem>,
    recentHistory: List<VideoHistoryEntry>,
    hasPermission: Boolean,
    settings: UserSettings,
    activeTab: BrowserTab,
    selectedFolderPath: String?,
    searchQuery: String,
    folderListState: LazyListState,
    folderGridState: LazyGridState,
    videoGridState: LazyGridState,
    videoListState: LazyListState,
    onActiveTabChange: (BrowserTab) -> Unit,
    onSelectedFolderPathChange: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onSettingsUpdate: ((UserSettings) -> UserSettings) -> Unit,
    onSettingsReplaceAll: (UserSettings) -> Unit,
    onPlayVideo: (VideoItem, List<VideoItem>, Boolean) -> Unit
) {
    val isTablet = widthSizeClass != WindowWidthSizeClass.Compact
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }

    var showSearch by remember { mutableStateOf(searchQuery.isNotBlank()) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showUrlDialog by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }
    var importedPlaylist by remember { mutableStateOf<List<PlaylistEntry>>(emptyList()) }
    var predictiveBackProgress by remember { mutableFloatStateOf(0f) }

    // Nested folders hierarchy path
    var treePath by remember { mutableStateOf(FolderTreeBuilder.ROOT_SENTINEL) }

    // Multi-Select batch state
    var selectedVideoIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedFolderPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    val inVideoMultiSelect = selectedVideoIds.isNotEmpty()
    val inFolderMultiSelect = selectedFolderPaths.isNotEmpty()
    var batchMoveCopyMode by remember { mutableStateOf<Boolean?>(null) } // true=move, false=copy
    var batchDeleteVideosConfirm by remember { mutableStateOf(false) }
    var batchDeleteFoldersConfirm by remember { mutableStateOf(false) }

    // Long-press menus & dialogs
    var menuVideo by remember { mutableStateOf<VideoItem?>(null) }
    var menuFolder by remember { mutableStateOf<VideoFolder?>(null) }
    var renameVideoTarget by remember { mutableStateOf<VideoItem?>(null) }
    var renameFolderTarget by remember { mutableStateOf<VideoFolder?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var deleteVideoTarget by remember { mutableStateOf<VideoItem?>(null) }
    var deleteFolderTarget by remember { mutableStateOf<VideoFolder?>(null) }
    var moveCopyTarget by remember { mutableStateOf<Pair<VideoItem, Boolean>?>(null) }
    var infoTextDialog by remember { mutableStateOf<Pair<String, String>?>(null) }

    val showMsg: (String) -> Unit = { msg -> scope.launch { snackbarHost.showSnackbar(msg) } }

    val m3uPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        runCatching {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: return@runCatching
            importedPlaylist = MxvRxNative.parseM3uPlaylist(content)
            showMsg("Imported ${importedPlaylist.size} items")
        }.onFailure { showMsg("Could not read M3U file") }
    }

    val historyByUri = remember(recentHistory) { recentHistory.associateBy { it.uri } }
    val selectedFolder = remember(folders, selectedFolderPath) {
        selectedFolderPath?.let { p -> folders.find { it.path == p } }
    }

    val sortedFolders = remember(folders, settings.pinnedFolders, settings.folderSortOrder) {
        MediaRepository.sortFolders(folders, settings.folderSortOrder, settings.pinnedFolders)
    }

    val commonRoot = remember(folders) {
        FolderTreeBuilder.findCommonRoot(folders.map { it.path })
    }

    val treeLevel = remember(folders, treePath, settings.pinnedFolders) {
        FolderTreeBuilder.buildLevel(
            items = folders.map { Triple(it.path, it.videos.size, it.totalSizeBytes to it.newestDateSec) },
            requestedPath = treePath,
            pinnedFolders = settings.pinnedFolders,
            rootLabel = "Storage"
        )
    }

    val sortedSubFolders = remember(treeLevel, settings.folderSortOrder) {
        val base: Comparator<NestedFolderNode> = when (settings.folderSortOrder) {
            FolderSortOrder.NAME_ASC -> Comparator { a, b -> MediaRepository.compareNatural(a.name, b.name) }
            FolderSortOrder.NAME_DESC -> Comparator { a, b -> MediaRepository.compareNatural(b.name, a.name) }
            FolderSortOrder.COUNT_DESC -> compareByDescending { it.totalVideoCount }
            FolderSortOrder.SIZE_DESC -> compareByDescending { it.totalSizeBytes }
            FolderSortOrder.DATE_DESC -> compareByDescending { it.latestModifiedEpochSec }
        }
        treeLevel.subFolders.sortedWith(compareByDescending<NestedFolderNode> { it.isPinned }.then(base))
    }

    val visibleVideos = remember(allVideos, selectedFolder, treeLevel, settings.nestedFoldersMode, searchQuery, settings.fileSortOrder, activeTab) {
        val base = when {
            activeTab == BrowserTab.FOLDERS && settings.nestedFoldersMode -> {
                allVideos.filter { it.folderPath in treeLevel.directVideoFolderPaths }
            }
            activeTab == BrowserTab.FOLDERS && selectedFolder != null -> selectedFolder.videos
            else -> allVideos
        }
        val filtered = if (searchQuery.isBlank()) base else {
            val q = searchQuery.lowercase()
            val pool = if (activeTab == BrowserTab.FOLDERS && settings.nestedFoldersMode) allVideos else base
            pool.filter { it.title.lowercase().contains(q) || it.displayName.lowercase().contains(q) }
        }
        MediaRepository.sortVideos(filtered, settings.fileSortOrder)
    }

    val canPopTree = activeTab == BrowserTab.FOLDERS &&
        settings.nestedFoldersMode &&
        FolderTreeBuilder.parentOf(treeLevel.currentPath, commonRoot) != null

    // Proper Folder / Tree / Selection / Tab Back Stack with Predictive Back Gesture animation!
    val canHandleBackInternally = inVideoMultiSelect || inFolderMultiSelect ||
        showSearch ||
        canPopTree ||
        (activeTab == BrowserTab.FOLDERS && selectedFolderPath != null && !isTablet && !settings.nestedFoldersMode) ||
        activeTab != BrowserTab.FOLDERS

    PredictiveBackHandler(enabled = canHandleBackInternally) { progress ->
        try {
            progress.collect { backEvent ->
                predictiveBackProgress = backEvent.progress
            }
            predictiveBackProgress = 0f
            when {
                inVideoMultiSelect -> selectedVideoIds = emptySet()
                inFolderMultiSelect -> selectedFolderPaths = emptySet()
                showSearch -> { showSearch = false; onSearchQueryChange("") }
                canPopTree -> treePath = FolderTreeBuilder.parentOf(treeLevel.currentPath, commonRoot) ?: commonRoot
                activeTab == BrowserTab.FOLDERS && selectedFolderPath != null && !isTablet && !settings.nestedFoldersMode ->
                    onSelectedFolderPathChange(null)
                activeTab != BrowserTab.FOLDERS -> onActiveTabChange(BrowserTab.FOLDERS)
            }
        } catch (_: CancellationException) {
            predictiveBackProgress = 0f
        }
    }

    val openStream: (String, String) -> Unit = { url, title ->
        val clean = url.trim()
        if (clean.isNotEmpty()) {
            val item = VideoItem(
                id = clean.hashCode().toLong(),
                uri = Uri.parse(clean),
                title = title.ifBlank { clean.substringAfterLast('/') },
                displayName = title.ifBlank { clean.substringAfterLast('/') },
                filePath = "",
                folderPath = "stream",
                folderName = "Network",
                durationMs = 0L,
                sizeBytes = 0L,
                width = 0,
                height = 0,
                mimeType = "video/*",
                dateAddedSec = System.currentTimeMillis() / 1000L,
                isNew = false,
                badges = MxvRxNative.detectFormatBadges(clean)
            )
            onPlayVideo(item, listOf(item), false)
        }
    }

    val runFabAction: (FabAction) -> Unit = { action ->
        when (action) {
            FabAction.PLAY_LAST -> {
                val last = recentHistory.firstOrNull()
                if (last != null) {
                    val match = allVideos.find { it.uri.toString() == last.uri }
                    if (match != null) {
                        val list = folders.find { it.path == match.folderPath }?.videos ?: listOf(match)
                        onPlayVideo(match, list, false)
                    } else {
                        openStream(last.uri, last.title)
                    }
                } else if (allVideos.isNotEmpty()) {
                    onPlayVideo(allVideos.first(), allVideos, false)
                } else {
                    showMsg("No recently played video yet — long-press FAB to stream a URL")
                }
            }
            FabAction.STREAM_URL -> showUrlDialog = true
            FabAction.IMPORT_M3U -> m3uPicker.launch(arrayOf("*/*"))
            FabAction.REFRESH -> { onRefresh(); showMsg("Library refreshed") }
        }
    }

    val toggleVideoSelection: (VideoItem) -> Unit = { v ->
        selectedVideoIds = if (v.id in selectedVideoIds) selectedVideoIds - v.id else selectedVideoIds + v.id
    }
    val toggleFolderSelection: (String) -> Unit = { path ->
        selectedFolderPaths = if (path in selectedFolderPaths) selectedFolderPaths - path else selectedFolderPaths + path
    }

    val shareMultipleVideos: (List<VideoItem>) -> Unit = { list ->
        if (list.isNotEmpty()) {
            runCatching {
                val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "video/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(list.map { it.uri }))
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Share ${list.size} videos"))
            }.onFailure { showMsg("Could not share selected videos") }
        }
    }

    // Cohesive Liquid Glass Ambient Backdrop wrapping entire app
    Box(
        Modifier
            .fillMaxSize()
            .background(LiquidGlass.ambientBackdropBrush())
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (predictiveBackProgress > 0f) {
                        val p = androidx.compose.animation.core.FastOutSlowInEasing.transform(predictiveBackProgress.coerceIn(0f, 1f))
                        val s = 1f - (p * 0.06f)
                        scaleX = s; scaleY = s
                        translationX = p * 68f
                        shape = RoundedCornerShape((p * 24f).dp)
                        clip = true
                    }
                }
        ) {
            if (isTablet) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    header = {
                        Box(
                            modifier = Modifier
                                .padding(top = 12.dp, bottom = 8.dp)
                                .size(46.dp)
                                .liquidGlass(RoundedCornerShape(15.dp), emphasized = true),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PlayArrow, "MXG", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                ) {
                    BrowserTab.entries.forEach { tab ->
                        NavigationRailItem(
                            selected = activeTab == tab,
                            onClick = {
                                selectedVideoIds = emptySet()
                                selectedFolderPaths = emptySet()
                                onActiveTabChange(tab)
                            },
                            icon = { TabIcon(tab) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                snackbarHost = { SnackbarHost(snackbarHost) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                        ),
                        title = {
                            when {
                                inVideoMultiSelect -> Text("${selectedVideoIds.size} selected", fontWeight = FontWeight.Bold)
                                inFolderMultiSelect -> Text("${selectedFolderPaths.size} folders", fontWeight = FontWeight.Bold)
                                showSearch -> OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    placeholder = { Text("Search videos...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        when {
                                            !isTablet && activeTab == BrowserTab.FOLDERS && !settings.nestedFoldersMode && selectedFolder != null ->
                                                selectedFolder.name
                                            activeTab == BrowserTab.FOLDERS && settings.nestedFoldersMode && treeLevel.breadcrumbs.size > 1 ->
                                                treeLevel.breadcrumbs.last().label
                                            else -> "MXG"
                                        },
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    if (selectedFolder == null || isTablet) {
                                        Box(
                                            modifier = Modifier
                                                .liquidGlass(RoundedCornerShape(8.dp), emphasized = true)
                                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                "GLASS",
                                                color = MaterialTheme.colorScheme.primary,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        actions = {
                            if (inVideoMultiSelect) {
                                IconButton(onClick = {
                                    selectedVideoIds = if (selectedVideoIds.size == visibleVideos.size) emptySet()
                                    else visibleVideos.map { it.id }.toSet()
                                }) { Icon(Icons.Rounded.SelectAll, "Select All") }
                                IconButton(onClick = { selectedVideoIds = emptySet() }) {
                                    Icon(Icons.Rounded.Close, "Cancel selection")
                                }
                            } else if (inFolderMultiSelect) {
                                IconButton(onClick = {
                                    val allPaths = if (settings.nestedFoldersMode) sortedSubFolders.map { it.path }.toSet()
                                    else sortedFolders.map { it.path }.toSet()
                                    selectedFolderPaths = if (selectedFolderPaths.size == allPaths.size) emptySet() else allPaths
                                }) { Icon(Icons.Rounded.SelectAll, "Select All") }
                                IconButton(onClick = { selectedFolderPaths = emptySet() }) {
                                    Icon(Icons.Rounded.Close, "Cancel selection")
                                }
                            } else if (activeTab == BrowserTab.FOLDERS || activeTab == BrowserTab.VIDEOS) {
                                IconButton(onClick = { showSearch = !showSearch; if (!showSearch) onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Search, "Search")
                                }
                                if (activeTab == BrowserTab.FOLDERS) {
                                    IconButton(onClick = {
                                        val next = !settings.nestedFoldersMode
                                        onSettingsUpdate { it.copy(nestedFoldersMode = next) }
                                        treePath = FolderTreeBuilder.ROOT_SENTINEL
                                        onSelectedFolderPathChange(null)
                                        showMsg(if (next) "Nested folder tree view" else "Flat folder view")
                                    }) {
                                        Icon(
                                            Icons.Rounded.AccountTree,
                                            "Toggle Nested Folders",
                                            tint = if (settings.nestedFoldersMode) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                val showingFolderRoot = activeTab == BrowserTab.FOLDERS && selectedFolder == null && !isTablet && !settings.nestedFoldersMode
                                IconButton(onClick = {
                                    if (showingFolderRoot) onSettingsUpdate { it.copy(folderGridView = !it.folderGridView) }
                                    else onSettingsUpdate { it.copy(gridView = !it.gridView) }
                                }) {
                                    val isGrid = if (showingFolderRoot) settings.folderGridView else settings.gridView
                                    Icon(
                                        if (isGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                        "Toggle View"
                                    )
                                }
                                Box {
                                    IconButton(onClick = { showSortMenu = true }) {
                                        Icon(Icons.AutoMirrored.Rounded.Sort, "Sort")
                                    }
                                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                                        if (showingFolderRoot) {
                                            FolderSortOrder.entries.forEach { order ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            order.label,
                                                            fontWeight = if (order == settings.folderSortOrder) FontWeight.Bold else FontWeight.Normal
                                                        )
                                                    },
                                                    onClick = {
                                                        onSettingsUpdate { it.copy(folderSortOrder = order) }
                                                        showSortMenu = false
                                                    }
                                                )
                                            }
                                        } else {
                                            SortOrder.entries.forEach { order ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            order.label,
                                                            fontWeight = if (order == settings.fileSortOrder) FontWeight.Bold else FontWeight.Normal
                                                        )
                                                    },
                                                    onClick = {
                                                        onSettingsUpdate { it.copy(fileSortOrder = order) }
                                                        showSortMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                IconButton(onClick = onRefresh) {
                                    Icon(Icons.Rounded.Refresh, "Refresh")
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!isTablet && !inVideoMultiSelect && !inFolderMultiSelect) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(bottom = 12.dp, start = 20.dp, end = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(58.dp)
                                    .liquidGlass(
                                        shape = RoundedCornerShape(999.dp),
                                        borderWidth = 1.dp,
                                        opacityOverride = if (MaterialTheme.colorScheme.background.luminance() < 0.4f) 0.24f else 0.88f
                                    )
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BrowserTab.entries.forEach { tab ->
                                    val selected = activeTab == tab
                                    val activeBg = MaterialTheme.colorScheme.primary.copy(
                                        alpha = if (MaterialTheme.colorScheme.background.luminance() < 0.4f) 0.22f else 0.14f
                                    )
                                    val contentTint = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (selected) activeBg else Color.Transparent)
                                            .clickable {
                                                onActiveTabChange(tab)
                                                if (tab != BrowserTab.FOLDERS) onSelectedFolderPathChange(null)
                                            }
                                            .padding(vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                                            androidx.compose.runtime.CompositionLocalProvider(
                                                androidx.compose.material3.LocalContentColor provides contentTint
                                            ) {
                                                TabIcon(tab)
                                            }
                                        }
                                        Spacer(Modifier.height(1.dp))
                                        Text(
                                            text = tab.label,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = contentTint,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (settings.showFab && activeTab != BrowserTab.SETTINGS && !inVideoMultiSelect && !inFolderMultiSelect) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = Color(0xFF140D24),
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .combinedClickable(
                                    onClick = { runFabAction(settings.fabSingleTapAction) },
                                    onLongClick = { runFabAction(settings.fabLongPressAction) }
                                )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val icon = when (settings.fabSingleTapAction) {
                                    FabAction.PLAY_LAST -> Icons.Rounded.PlayArrow
                                    FabAction.STREAM_URL -> Icons.Rounded.Link
                                    FabAction.IMPORT_M3U -> Icons.AutoMirrored.Rounded.PlaylistPlay
                                    FabAction.REFRESH -> Icons.Rounded.Refresh
                                }
                                Icon(icon, settings.fabSingleTapAction.label, modifier = Modifier.size(26.dp))
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(Modifier.fillMaxSize().padding(innerPadding)) {
                    if (!hasPermission && activeTab != BrowserTab.SETTINGS && activeTab != BrowserTab.HISTORY) {
                        PermissionPrompt(onGrant = onRequestPermission)
                    } else {
                        when (activeTab) {
                            BrowserTab.FOLDERS -> {
                                if (settings.nestedFoldersMode) {
                                    NestedFolderBrowser(
                                        breadcrumbs = treeLevel.breadcrumbs,
                                        subFolders = sortedSubFolders,
                                        directVideos = visibleVideos,
                                        historyByUri = historyByUri,
                                        settings = settings,
                                        isTablet = isTablet,
                                        selectedFolderPaths = selectedFolderPaths,
                                        selectedVideoIds = selectedVideoIds,
                                        inFolderMultiSelect = inFolderMultiSelect,
                                        inVideoMultiSelect = inVideoMultiSelect,
                                        onNavigate = { targetPath -> treePath = targetPath },
                                        onFolderLongPress = { node ->
                                            val match = folders.find { it.path == node.path }
                                            if (match != null) menuFolder = match
                                            else toggleFolderSelection(node.path)
                                        },
                                        onToggleFolderSelect = toggleFolderSelection,
                                        onPlayVideo = { v, l ->
                                            if (inVideoMultiSelect) toggleVideoSelection(v) else onPlayVideo(v, l, false)
                                        },
                                        onVideoLongPress = { v ->
                                            if (inVideoMultiSelect) toggleVideoSelection(v) else menuVideo = v
                                        }
                                    )
                                } else if (isTablet) {
                                    Row(Modifier.fillMaxSize()) {
                                        FolderPane(
                                            folders = sortedFolders,
                                            selectedPath = selectedFolder?.path,
                                            pinnedPaths = settings.pinnedFolders,
                                            selectedPathsMulti = selectedFolderPaths,
                                            inMultiSelect = inFolderMultiSelect,
                                            gridView = false,
                                            listState = folderListState,
                                            gridState = folderGridState,
                                            settings = settings,
                                            onSelect = {
                                                if (inFolderMultiSelect) toggleFolderSelection(it.path)
                                                else onSelectedFolderPathChange(it.path)
                                            },
                                            onLongPress = {
                                                if (inFolderMultiSelect) toggleFolderSelection(it.path)
                                                else menuFolder = it
                                            },
                                            onTogglePin = { path ->
                                                onSettingsUpdate { s ->
                                                    val next = if (path in s.pinnedFolders) s.pinnedFolders - path else s.pinnedFolders + path
                                                    s.copy(pinnedFolders = next)
                                                }
                                            },
                                            modifier = Modifier.weight(0.36f).fillMaxHeight()
                                        )
                                        Box(Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outline.copy(0.4f)))
                                        VideoCollectionPane(
                                            videos = visibleVideos,
                                            historyByUri = historyByUri,
                                            settings = settings,
                                            isTablet = true,
                                            selectedIds = selectedVideoIds,
                                            inMultiSelect = inVideoMultiSelect,
                                            gridState = videoGridState,
                                            listState = videoListState,
                                            onPlay = { v, l ->
                                                if (inVideoMultiSelect) toggleVideoSelection(v) else onPlayVideo(v, l, false)
                                            },
                                            onLongPress = { v ->
                                                if (inVideoMultiSelect) toggleVideoSelection(v) else menuVideo = v
                                            },
                                            modifier = Modifier.weight(0.64f).fillMaxHeight()
                                        )
                                    }
                                } else if (selectedFolder == null) {
                                    FolderPane(
                                        folders = sortedFolders,
                                        selectedPath = null,
                                        pinnedPaths = settings.pinnedFolders,
                                        selectedPathsMulti = selectedFolderPaths,
                                        inMultiSelect = inFolderMultiSelect,
                                        gridView = settings.folderGridView,
                                        listState = folderListState,
                                        gridState = folderGridState,
                                        settings = settings,
                                        onSelect = {
                                            if (inFolderMultiSelect) toggleFolderSelection(it.path)
                                            else onSelectedFolderPathChange(it.path)
                                        },
                                        onLongPress = {
                                            if (inFolderMultiSelect) toggleFolderSelection(it.path)
                                            else menuFolder = it
                                        },
                                        onTogglePin = { path ->
                                            onSettingsUpdate { s ->
                                                val next = if (path in s.pinnedFolders) s.pinnedFolders - path else s.pinnedFolders + path
                                                s.copy(pinnedFolders = next)
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    // Phone layout fix: REMOVED "← Back to Folders" button; Predictive Back & top bar handle navigation cleanly!
                                    VideoCollectionPane(
                                        videos = visibleVideos,
                                        historyByUri = historyByUri,
                                        settings = settings,
                                        isTablet = false,
                                        selectedIds = selectedVideoIds,
                                        inMultiSelect = inVideoMultiSelect,
                                        gridState = videoGridState,
                                        listState = videoListState,
                                        onPlay = { v, l ->
                                            if (inVideoMultiSelect) toggleVideoSelection(v) else onPlayVideo(v, l, false)
                                        },
                                        onLongPress = { v ->
                                            if (inVideoMultiSelect) toggleVideoSelection(v) else menuVideo = v
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            BrowserTab.VIDEOS -> {
                                VideoCollectionPane(
                                    videos = visibleVideos,
                                    historyByUri = historyByUri,
                                    settings = settings,
                                    isTablet = isTablet,
                                    selectedIds = selectedVideoIds,
                                    inMultiSelect = inVideoMultiSelect,
                                    gridState = videoGridState,
                                    listState = videoListState,
                                    onPlay = { v, l ->
                                        if (inVideoMultiSelect) toggleVideoSelection(v) else onPlayVideo(v, l, false)
                                    },
                                    onLongPress = { v ->
                                        if (inVideoMultiSelect) toggleVideoSelection(v) else menuVideo = v
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            BrowserTab.HISTORY -> {
                                LibraryHistoryPane(
                                    recent = recentHistory,
                                    importedPlaylist = importedPlaylist,
                                    onOpenUrl = { showUrlDialog = true },
                                    onImportM3u = { m3uPicker.launch(arrayOf("*/*")) },
                                    onResumeHistory = { entry ->
                                        val match = allVideos.find { it.uri.toString() == entry.uri }
                                        if (match != null) {
                                            val list = folders.find { it.path == match.folderPath }?.videos ?: listOf(match)
                                            onPlayVideo(match, list, false)
                                        } else {
                                            openStream(entry.uri, entry.title)
                                        }
                                    },
                                    onPlayPlaylistItem = { p -> openStream(p.uri, p.title) }
                                )
                            }
                            BrowserTab.SETTINGS -> {
                                SettingsScreen(
                                    settings = settings,
                                    isTablet = isTablet,
                                    onUpdate = onSettingsUpdate,
                                    onReplaceAll = onSettingsReplaceAll,
                                    onMessage = showMsg
                                )
                            }
                        }
                    }

                    // Floating Liquid Glass Batch Action Bar for Multi-Selected Videos
                    androidx.compose.animation.AnimatedVisibility(
                        visible = inVideoMultiSelect,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
                    ) {
                        val selectedList = allVideos.filter { it.id in selectedVideoIds }
                        Row(
                            modifier = Modifier
                                .liquidGlass(RoundedCornerShape(24.dp), emphasized = true)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { batchMoveCopyMode = true }) {
                                Icon(Icons.AutoMirrored.Rounded.DriveFileMove, "Move")
                            }
                            IconButton(onClick = { batchMoveCopyMode = false }) {
                                Icon(Icons.Rounded.ContentCopy, "Copy")
                            }
                            IconButton(onClick = {
                                shareMultipleVideos(selectedList)
                                selectedVideoIds = emptySet()
                            }) {
                                Icon(Icons.Rounded.Share, "Share")
                            }
                            IconButton(onClick = { batchDeleteVideosConfirm = true }) {
                                Icon(Icons.Rounded.Delete, "Delete", tint = Color(0xFFFCA5A5))
                            }
                        }
                    }

                    // Floating Liquid Glass Batch Action Bar for Multi-Selected Folders
                    androidx.compose.animation.AnimatedVisibility(
                        visible = inFolderMultiSelect,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .liquidGlass(RoundedCornerShape(24.dp), emphasized = true)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                onSettingsUpdate { s -> s.copy(pinnedFolders = s.pinnedFolders + selectedFolderPaths) }
                                showMsg("Pinned ${selectedFolderPaths.size} folders")
                                selectedFolderPaths = emptySet()
                            }) { Icon(Icons.Rounded.PushPin, "Pin") }
                            IconButton(onClick = {
                                onSettingsUpdate { s -> s.copy(hiddenFolders = s.hiddenFolders + selectedFolderPaths) }
                                showMsg("Hidden ${selectedFolderPaths.size} folders")
                                selectedFolderPaths = emptySet()
                                onRefresh()
                            }) { Icon(Icons.Rounded.VisibilityOff, "Hide") }
                            IconButton(onClick = { batchDeleteFoldersConfirm = true }) {
                                Icon(Icons.Rounded.Delete, "Delete", tint = Color(0xFFFCA5A5))
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press Video Action Sheet (includes Select Multiple!)
    menuVideo?.let { v ->
        ModalBottomSheet(
            onDismissRequest = { menuVideo = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Text(v.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp), maxLines = 2)
                ActionRow("Play", Icons.Rounded.PlayArrow) { menuVideo = null; onPlayVideo(v, visibleVideos, false) }
                ActionRow("Play from Start", Icons.Rounded.Replay) { menuVideo = null; onPlayVideo(v, visibleVideos, true) }
                ActionRow("Select Multiple", Icons.Rounded.CheckCircle) { menuVideo = null; toggleVideoSelection(v) }
                ActionRow("Rename", Icons.Rounded.DriveFileRenameOutline) {
                    menuVideo = null; renameInput = v.title; renameVideoTarget = v
                }
                ActionRow("Move to Folder", Icons.AutoMirrored.Rounded.DriveFileMove) { menuVideo = null; moveCopyTarget = v to true }
                ActionRow("Copy to Folder", Icons.Rounded.ContentCopy) { menuVideo = null; moveCopyTarget = v to false }
                ActionRow("Share", Icons.Rounded.Share) { menuVideo = null; FileOperations.shareVideo(context, v) }
                ActionRow("Delete", Icons.Rounded.Delete) { menuVideo = null; deleteVideoTarget = v }
                ActionRow("Info", Icons.Rounded.Info) {
                    menuVideo = null
                    infoTextDialog = v.title to buildString {
                        appendLine("Filename: ${v.displayName}")
                        appendLine("Folder: ${v.folderPath}")
                        appendLine("Duration: ${MediaRepository.formatDuration(v.durationMs)}")
                        appendLine("Size: ${MediaRepository.formatSize(v.sizeBytes)}")
                        appendLine("Resolution: ${v.width}×${v.height}")
                        appendLine("Added: ${MediaRepository.formatDateShort(v.dateAddedSec)}")
                        append("Format: ${v.badges.asOrderedList().joinToString(" • ").ifBlank { v.mimeType }}")
                    }
                }
            }
        }
    }

    // Long-press Folder Action Sheet (includes Select Multiple!)
    menuFolder?.let { f ->
        val pinned = f.path in settings.pinnedFolders
        ModalBottomSheet(
            onDismissRequest = { menuFolder = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
        ) {
            Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                Text(f.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                ActionRow("Open Folder", Icons.Rounded.Folder) { menuFolder = null; onSelectedFolderPathChange(f.path) }
                ActionRow("Select Multiple", Icons.Rounded.CheckCircle) { menuFolder = null; toggleFolderSelection(f.path) }
                ActionRow(if (pinned) "Unpin Folder" else "Pin to Top", Icons.Rounded.PushPin) {
                    menuFolder = null
                    onSettingsUpdate { s ->
                        val next = if (pinned) s.pinnedFolders - f.path else s.pinnedFolders + f.path
                        s.copy(pinnedFolders = next)
                    }
                }
                ActionRow("Hide Folder", Icons.Rounded.VisibilityOff) {
                    menuFolder = null
                    onSettingsUpdate { s -> s.copy(hiddenFolders = s.hiddenFolders + f.path) }
                    showMsg("Hidden \"${f.name}\" (restore in Settings → Files & Library)")
                    onRefresh()
                }
                ActionRow("Rename Folder", Icons.Rounded.DriveFileRenameOutline) {
                    menuFolder = null; renameInput = f.name; renameFolderTarget = f
                }
                ActionRow("Delete Folder Contents", Icons.Rounded.Delete) { menuFolder = null; deleteFolderTarget = f }
                ActionRow("Info", Icons.Rounded.Info) {
                    menuFolder = null
                    infoTextDialog = f.name to buildString {
                        appendLine("Path: ${f.path}")
                        appendLine("Videos: ${f.videos.size}")
                        appendLine("Total Duration: ${MediaRepository.formatDuration(f.totalDurationMs)}")
                        append("Total Size: ${MediaRepository.formatSize(f.totalSizeBytes)}")
                    }
                }
            }
        }
    }

    // Batch Move / Copy Picker
    batchMoveCopyMode?.let { isMove ->
        val selectedList = allVideos.filter { it.id in selectedVideoIds }
        AlertDialog(
            onDismissRequest = { batchMoveCopyMode = null },
            title = { Text(if (isMove) "Move ${selectedList.size} Videos" else "Copy ${selectedList.size} Videos") },
            text = {
                LazyColumn(Modifier.height(280.dp)) {
                    items(sortedFolders) { dest ->
                        ListItem(
                            headlineContent = { Text(dest.name) },
                            supportingContent = { Text(dest.path, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingContent = { Icon(Icons.Rounded.Folder, null) },
                            modifier = Modifier.combinedClickable(onClick = {
                                batchMoveCopyMode = null
                                selectedVideoIds = emptySet()
                                scope.launch {
                                    var okCount = 0
                                    for (v in selectedList) {
                                        if (v.folderPath == dest.path) continue
                                        val res = if (isMove) FileOperations.moveVideo(context, v, dest.path)
                                        else FileOperations.copyVideo(context, v, dest.path)
                                        if (res.ok) okCount++
                                    }
                                    showMsg("${if (isMove) "Moved" else "Copied"} $okCount/${selectedList.size} videos")
                                    onRefresh()
                                }
                            })
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { batchMoveCopyMode = null }) { Text("Cancel") } }
        )
    }

    if (batchDeleteVideosConfirm) {
        val selectedList = allVideos.filter { it.id in selectedVideoIds }
        AlertDialog(
            onDismissRequest = { batchDeleteVideosConfirm = false },
            title = { Text("Delete ${selectedList.size} Videos?") },
            text = { Text("Permanently delete the selected videos?") },
            confirmButton = {
                Button(onClick = {
                    batchDeleteVideosConfirm = false
                    selectedVideoIds = emptySet()
                    scope.launch {
                        var okCount = 0
                        for (v in selectedList) {
                            if (FileOperations.deleteVideo(context, v).ok) okCount++
                        }
                        showMsg("Deleted $okCount/${selectedList.size} videos")
                        onRefresh()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { batchDeleteVideosConfirm = false }) { Text("Cancel") } }
        )
    }

    if (batchDeleteFoldersConfirm) {
        val targets = folders.filter { it.path in selectedFolderPaths }
        AlertDialog(
            onDismissRequest = { batchDeleteFoldersConfirm = false },
            title = { Text("Delete ${targets.size} Folders?") },
            text = { Text("Delete all videos inside the selected folders?") },
            confirmButton = {
                Button(onClick = {
                    batchDeleteFoldersConfirm = false
                    selectedFolderPaths = emptySet()
                    scope.launch {
                        var okCount = 0
                        for (f in targets) {
                            if (FileOperations.deleteFolder(context, f).ok) okCount++
                        }
                        showMsg("Cleared $okCount/${targets.size} folders")
                        onRefresh()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { batchDeleteFoldersConfirm = false }) { Text("Cancel") } }
        )
    }

    // Rename Video Dialog
    renameVideoTarget?.let { v ->
        AlertDialog(
            onDismissRequest = { renameVideoTarget = null },
            title = { Text("Rename Video") },
            text = { OutlinedTextField(value = renameInput, onValueChange = { renameInput = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                Button(onClick = {
                    val newName = renameInput
                    renameVideoTarget = null
                    scope.launch {
                        val res = FileOperations.renameVideo(context, v, newName)
                        showMsg(res.message)
                        if (res.ok) onRefresh()
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameVideoTarget = null }) { Text("Cancel") } }
        )
    }

    // Rename Folder Dialog
    renameFolderTarget?.let { f ->
        AlertDialog(
            onDismissRequest = { renameFolderTarget = null },
            title = { Text("Rename Folder") },
            text = { OutlinedTextField(value = renameInput, onValueChange = { renameInput = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                Button(onClick = {
                    val newName = renameInput
                    renameFolderTarget = null
                    scope.launch {
                        val res = FileOperations.renameFolder(context, f, newName)
                        showMsg(res.message)
                        if (res.ok) onRefresh()
                    }
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameFolderTarget = null }) { Text("Cancel") } }
        )
    }

    // Delete Video Confirmation
    deleteVideoTarget?.let { v ->
        AlertDialog(
            onDismissRequest = { deleteVideoTarget = null },
            title = { Text("Delete Video?") },
            text = { Text("Permanently delete \"${v.displayName}\"?") },
            confirmButton = {
                Button(onClick = {
                    deleteVideoTarget = null
                    scope.launch {
                        val res = FileOperations.deleteVideo(context, v)
                        showMsg(res.message)
                        if (res.ok) onRefresh()
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteVideoTarget = null }) { Text("Cancel") } }
        )
    }

    // Delete Folder Confirmation
    deleteFolderTarget?.let { f ->
        AlertDialog(
            onDismissRequest = { deleteFolderTarget = null },
            title = { Text("Delete Folder Contents?") },
            text = { Text("Delete all ${f.videos.size} videos inside \"${f.name}\"?") },
            confirmButton = {
                Button(onClick = {
                    deleteFolderTarget = null
                    scope.launch {
                        val res = FileOperations.deleteFolder(context, f)
                        showMsg(res.message)
                        if (res.ok) {
                            if (selectedFolderPath == f.path) onSelectedFolderPathChange(null)
                            onRefresh()
                        }
                    }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteFolderTarget = null }) { Text("Cancel") } }
        )
    }

    // Move / Copy Folder Picker Dialog
    moveCopyTarget?.let { (v, isMove) ->
        AlertDialog(
            onDismissRequest = { moveCopyTarget = null },
            title = { Text(if (isMove) "Move to Folder" else "Copy to Folder") },
            text = {
                LazyColumn(Modifier.height(280.dp)) {
                    items(sortedFolders.filter { it.path != v.folderPath }) { dest ->
                        ListItem(
                            headlineContent = { Text(dest.name) },
                            supportingContent = { Text(dest.path, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingContent = { Icon(Icons.Rounded.Folder, null) },
                            modifier = Modifier.combinedClickable(onClick = {
                                moveCopyTarget = null
                                scope.launch {
                                    val res = if (isMove) FileOperations.moveVideo(context, v, dest.path)
                                    else FileOperations.copyVideo(context, v, dest.path)
                                    showMsg(res.message)
                                    if (res.ok) onRefresh()
                                }
                            })
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { moveCopyTarget = null }) { Text("Cancel") } }
        )
    }

    infoTextDialog?.let { (title, body) ->
        AlertDialog(
            onDismissRequest = { infoTextDialog = null },
            title = { Text(title) },
            text = { Text(body) },
            confirmButton = { TextButton(onClick = { infoTextDialog = null }) { Text("Close") } }
        )
    }

    if (showUrlDialog) {
        AlertDialog(
            onDismissRequest = { showUrlDialog = false },
            title = { Text("Open Network Stream / URL") },
            text = {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("https://... (.mp4, .mkv, .m3u8)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val target = urlInput
                    showUrlDialog = false; urlInput = ""
                    openStream(target, "Network Stream")
                }) { Text("Play") }
            },
            dismissButton = { TextButton(onClick = { showUrlDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NestedFolderBrowser(
    breadcrumbs: List<BreadcrumbCrumb>,
    subFolders: List<NestedFolderNode>,
    directVideos: List<VideoItem>,
    historyByUri: Map<String, VideoHistoryEntry>,
    settings: UserSettings,
    isTablet: Boolean,
    selectedFolderPaths: Set<String>,
    selectedVideoIds: Set<Long>,
    inFolderMultiSelect: Boolean,
    inVideoMultiSelect: Boolean,
    onNavigate: (String) -> Unit,
    onFolderLongPress: (NestedFolderNode) -> Unit,
    onToggleFolderSelect: (String) -> Unit,
    onPlayVideo: (VideoItem, List<VideoItem>) -> Unit,
    onVideoLongPress: (VideoItem) -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        // Liquid Glass Breadcrumb Trail
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .liquidGlass(RoundedCornerShape(14.dp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            breadcrumbs.forEachIndexed { idx, crumb ->
                val isLast = idx == breadcrumbs.lastIndex
                Text(
                    crumb.label,
                    fontSize = 12.sp,
                    fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                    color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onNavigate(crumb.path) }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                if (!isLast) {
                    Icon(
                        Icons.Rounded.ChevronRight,
                        null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(subFolders, key = { "tree_${it.path}" }) { node ->
                val selectedMulti = node.path in selectedFolderPaths
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(18.dp), emphasized = selectedMulti || node.isPinned)
                        .combinedClickable(
                            onClick = {
                                if (inFolderMultiSelect) onToggleFolderSelect(node.path)
                                else onNavigate(node.path)
                            },
                            onLongClick = { onFolderLongPress(node) }
                        )
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (inFolderMultiSelect) {
                                if (selectedMulti) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked
                            } else Icons.Rounded.Folder,
                            null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(node.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val info = buildString {
                            if (node.subFolderCount > 0) append("${node.subFolderCount} folders • ")
                            append("${node.totalVideoCount} videos • ${MediaRepository.formatSize(node.totalSizeBytes)}")
                        }
                        Text(info, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.6f))
                }
            }
            items(directVideos, key = { "vid_${it.id}" }) { video ->
                val hist = historyByUri[video.uri.toString()]
                val progress = if (hist != null && hist.durationMs > 0) (hist.positionMs.toFloat() / hist.durationMs).coerceIn(0f, 1f) else 0f
                val selected = video.id in selectedVideoIds
                VideoListCard(
                    video = video,
                    progress = progress,
                    settings = settings,
                    isSelected = selected,
                    inMultiSelect = inVideoMultiSelect,
                    onClick = { onPlayVideo(video, directVideos) },
                    onLongPress = { onVideoLongPress(video) }
                )
            }
            if (subFolders.isEmpty() && directVideos.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No folders or videos here", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick)
    )
}

@Composable
private fun TabIcon(tab: BrowserTab) {
    when (tab) {
        BrowserTab.FOLDERS -> Icon(Icons.Rounded.Folder, null)
        BrowserTab.VIDEOS -> Icon(Icons.Rounded.VideoLibrary, null)
        BrowserTab.HISTORY -> Icon(Icons.Rounded.History, null)
        BrowserTab.SETTINGS -> Icon(Icons.Rounded.Settings, null)
    }
}

@Composable
private fun PermissionPrompt(onGrant: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(84.dp).liquidGlass(RoundedCornerShape(24.dp), emphasized = true),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.VideoLibrary, null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(18.dp))
        Text("Access Your Videos", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Grant storage permission to browse local folders, crisp thumbnails, and resume positions.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onGrant) { Text("Grant Media Access") }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderPane(
    folders: List<VideoFolder>,
    selectedPath: String?,
    pinnedPaths: Set<String>,
    selectedPathsMulti: Set<String>,
    inMultiSelect: Boolean,
    gridView: Boolean,
    listState: LazyListState,
    gridState: LazyGridState,
    settings: UserSettings,
    onSelect: (VideoFolder) -> Unit,
    onLongPress: (VideoFolder) -> Unit,
    onTogglePin: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (folders.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("No video folders found", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    if (gridView) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            state = gridState,
            modifier = modifier,
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(folders, key = { it.path }) { folder ->
                val selected = folder.path == selectedPath || folder.path in selectedPathsMulti
                Column(
                    modifier = Modifier
                        .liquidGlass(RoundedCornerShape(18.dp), emphasized = selected)
                        .combinedClickable(
                            onClick = { onSelect(folder) },
                            onLongClick = { onLongPress(folder) }
                        )
                        .padding(14.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        if (inMultiSelect) {
                            Icon(
                                if (folder.path in selectedPathsMulti) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            FolderEmblemIcon(folder.emblem)
                        }
                        if (settings.showFieldNewBadge && folder.hasNew) {
                            Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary) {
                                Text("NEW", color = Color(0xFF140D24), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(folder.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${folder.videos.size} videos • ${MediaRepository.formatSize(folder.totalSizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = modifier,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(folders, key = { it.path }) { folder ->
                val selected = folder.path == selectedPath || folder.path in selectedPathsMulti
                val pinned = folder.path in pinnedPaths
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(18.dp), emphasized = selected)
                        .combinedClickable(
                            onClick = { onSelect(folder) },
                            onLongClick = { onLongPress(folder) }
                        )
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (inMultiSelect) {
                            Icon(
                                if (folder.path in selectedPathsMulti) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        } else FolderEmblemIcon(folder.emblem)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                folder.name,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (settings.showFieldNewBadge && folder.hasNew) {
                                Spacer(Modifier.width(6.dp))
                                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primary) {
                                    Text("NEW", color = Color(0xFF140D24), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                }
                            }
                        }
                        Text(
                            "${folder.videos.size} videos • ${MediaRepository.formatSize(folder.totalSizeBytes)} • ${MediaRepository.formatDuration(folder.totalDurationMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!inMultiSelect) {
                        IconButton(onClick = { onTogglePin(folder.path) }) {
                            Icon(
                                Icons.Rounded.PushPin,
                                "Pin",
                                tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderEmblemIcon(emblem: String) {
    val icon = when (emblem) {
        "download" -> Icons.Rounded.Download
        "camera" -> Icons.Rounded.CameraAlt
        "movie" -> Icons.Rounded.Movie
        "screenshot" -> Icons.Rounded.Screenshot
        "chat" -> Icons.AutoMirrored.Rounded.Chat
        "telegram" -> Icons.AutoMirrored.Rounded.Send
        "tv" -> Icons.Rounded.LiveTv
        else -> Icons.Rounded.Folder
    }
    Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
}

@Composable
private fun VideoCollectionPane(
    videos: List<VideoItem>,
    historyByUri: Map<String, VideoHistoryEntry>,
    settings: UserSettings,
    isTablet: Boolean,
    selectedIds: Set<Long>,
    inMultiSelect: Boolean,
    gridState: LazyGridState,
    listState: LazyListState,
    onPlay: (VideoItem, List<VideoItem>) -> Unit,
    onLongPress: (VideoItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (videos.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("No videos found", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    if (settings.gridView) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = if (isTablet) 210.dp else 160.dp),
            state = gridState,
            modifier = modifier,
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(videos, key = { it.id }) { video ->
                val hist = historyByUri[video.uri.toString()]
                val progress = if (hist != null && hist.durationMs > 0) (hist.positionMs.toFloat() / hist.durationMs).coerceIn(0f, 1f) else 0f
                VideoGridCard(
                    video = video,
                    progress = progress,
                    settings = settings,
                    isSelected = video.id in selectedIds,
                    inMultiSelect = inMultiSelect,
                    onClick = { onPlay(video, videos) },
                    onLongPress = { onLongPress(video) }
                )
            }
        }
    } else {
        LazyColumn(
            state = listState,
            modifier = modifier,
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(videos, key = { it.id }) { video ->
                val hist = historyByUri[video.uri.toString()]
                val progress = if (hist != null && hist.durationMs > 0) (hist.positionMs.toFloat() / hist.durationMs).coerceIn(0f, 1f) else 0f
                VideoListCard(
                    video = video,
                    progress = progress,
                    settings = settings,
                    isSelected = video.id in selectedIds,
                    inMultiSelect = inMultiSelect,
                    onClick = { onPlay(video, videos) },
                    onLongPress = { onLongPress(video) }
                )
            }
        }
    }
}

@Composable
private fun HighQualityVideoThumb(video: VideoItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val initialFile = remember(video.uri, video.sizeBytes, video.dateAddedSec) {
        val f = com.mxvrx.player.core.ThumbnailCache.getCacheFile(context, video)
        if (f.exists() && f.length() > 512L) f else null
    }
    var thumbFile by remember(video.uri, video.sizeBytes, video.dateAddedSec) {
        mutableStateOf(initialFile)
    }
    androidx.compose.runtime.LaunchedEffect(video.uri, video.sizeBytes, video.dateAddedSec) {
        if (thumbFile == null) {
            thumbFile = com.mxvrx.player.core.ThumbnailCache.getOrCreate(context, video)
        }
    }
    val model = thumbFile
    if (model != null) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(model)
                .memoryCacheKey(model.name)
                .diskCacheKey(model.name)
                .crossfade(true)
                .build(),
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(modifier.background(Color(0xFF161322)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Movie, null, tint = Color.White.copy(0.28f), modifier = Modifier.size(30.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoGridCard(
    video: VideoItem,
    progress: Float,
    settings: UserSettings,
    isSelected: Boolean,
    inMultiSelect: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    Column(
        modifier = Modifier
            .liquidGlass(RoundedCornerShape(16.dp), emphasized = isSelected)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (settings.showThumbnails) {
                HighQualityVideoThumb(video, Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.Movie, null, tint = Color.White.copy(0.4f), modifier = Modifier.size(36.dp))
            }
            if (inMultiSelect) {
                Icon(
                    if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    null,
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).background(Color.Black.copy(0.55f), CircleShape)
                )
            }
            if (settings.showFieldDuration) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(0.76f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(MediaRepository.formatDuration(video.durationMs), color = Color.White, fontSize = 10.sp)
                }
            }
            if (settings.showFieldNewBadge && video.isNew && !inMultiSelect) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text("NEW", color = Color(0xFF140D24), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            if (settings.showFieldProgress && progress > 0.02f) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = Color.White.copy(0.25f)
                )
            }
        }
        Column(Modifier.padding(10.dp)) {
            Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = buildList {
                if (settings.showFieldSize) add(MediaRepository.formatSize(video.sizeBytes))
                if (settings.showFieldResolution) video.badges.asOrderedList().take(2).forEach(::add)
                if (settings.showFieldDate) add(MediaRepository.formatDateShort(video.dateAddedSec))
            }.filter { it.isNotBlank() }.joinToString(" • ")
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(3.dp))
                Text(meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VideoListCard(
    video: VideoItem,
    progress: Float,
    settings: UserSettings,
    isSelected: Boolean,
    inMultiSelect: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(16.dp), emphasized = isSelected)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (inMultiSelect) {
            Icon(
                if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp)
            )
        }
        Box(
            Modifier.width(124.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(11.dp)).background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (settings.showThumbnails) {
                HighQualityVideoThumb(video, Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.Movie, null, tint = Color.White.copy(0.4f))
            }
            if (settings.showFieldProgress && progress > 0.02f) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp).align(Alignment.BottomCenter),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = buildList {
                if (settings.showFieldDuration) add(MediaRepository.formatDuration(video.durationMs))
                if (settings.showFieldSize) add(MediaRepository.formatSize(video.sizeBytes))
                if (settings.showFieldDate) add(MediaRepository.formatDateShort(video.dateAddedSec))
            }.filter { it.isNotBlank() }.joinToString(" • ")
            if (meta.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (settings.showFieldResolution) {
                val badgeText = video.badges.asOrderedList().take(4).joinToString("  ")
                if (badgeText.isNotEmpty()) {
                    Text(badgeText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun LibraryHistoryPane(
    recent: List<VideoHistoryEntry>,
    importedPlaylist: List<PlaylistEntry>,
    onOpenUrl: () -> Unit,
    onImportM3u: () -> Unit,
    onResumeHistory: (VideoHistoryEntry) -> Unit,
    onPlayPlaylistItem: (PlaylistEntry) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onOpenUrl, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.Link, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Play Stream URL")
                }
                OutlinedButton(onClick = onImportM3u, modifier = Modifier.weight(1f)) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import M3U")
                }
            }
        }
        if (recent.isNotEmpty()) {
            item { Text("Continue Watching", style = MaterialTheme.typography.titleMedium) }
            items(recent, key = { it.uri }) { entry ->
                val prog = if (entry.durationMs > 0) (entry.positionMs.toFloat() / entry.durationMs).coerceIn(0f, 1f) else 0f
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(16.dp))
                        .clickable { onResumeHistory(entry) }
                        .padding(14.dp)
                ) {
                    Text(entry.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${MediaRepository.formatDuration(entry.positionMs)} / ${MediaRepository.formatDuration(entry.durationMs)}" +
                            if (entry.bookmarks.isNotEmpty()) " • ${entry.bookmarks.size} bookmarks" else "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { prog },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        if (importedPlaylist.isNotEmpty()) {
            item { Text("Imported M3U Playlist (${importedPlaylist.size})", style = MaterialTheme.typography.titleMedium) }
            items(importedPlaylist) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(14.dp))
                        .clickable { onPlayPlaylistItem(item) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.LiveTv, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        item.groupTitle?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
        if (recent.isEmpty() && importedPlaylist.isEmpty()) {
            item {
                Text(
                    "Your watched videos, resume positions, bookmarks, and imported M3U playlists appear here—stored atomically by the MXG Rust engine.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }
}
