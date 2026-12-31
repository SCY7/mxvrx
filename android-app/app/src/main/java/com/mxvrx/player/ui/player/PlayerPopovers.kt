package com.mxvrx.player.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mxvrx.player.core.MediaRepository
import com.mxvrx.player.core.OnlineSubtitleClient
import com.mxvrx.player.core.OnlineSubtitleResult
import com.mxvrx.player.ui.theme.liquidGlassActiveChip
import com.mxvrx.player.ui.theme.liquidGlassCapsule
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Compact inline Liquid Glass popover for tapping the video title (shows media specs + quick folder switch).
 */
@Composable
fun InlineMediaInfoPopover(
    title: String,
    fileName: String,
    resolution: String,
    decoderLabel: String,
    codecInfo: String,
    sizeBytes: Long,
    durationMs: Long,
    chaptersCount: Int,
    overlayOpacity: Float,
    onOpenFolderList: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(min = 240.dp, max = 360.dp)
            .liquidGlassCapsule(opacity = overlayOpacity.coerceIn(0.68f, 0.94f), shape = RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(0.7f), modifier = Modifier.size(16.dp))
            }
        }
        Text(fileName, color = Color.White.copy(0.68f), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("Resolution: $resolution  •  Decoder: $decoderLabel", color = Color.White, fontSize = 11.5.sp)
        if (codecInfo.isNotBlank()) {
            Text(codecInfo, color = Color.White.copy(0.85f), fontSize = 11.sp)
        }
        Text(
            "Size: ${MediaRepository.formatSize(sizeBytes)}  •  ${MediaRepository.formatDuration(durationMs)}  •  $chaptersCount ch",
            color = Color.White.copy(0.72f),
            fontSize = 11.sp
        )
        Spacer(Modifier.height(2.dp))
        OutlinedButton(
            onClick = { onDismiss(); onOpenFolderList() },
            modifier = Modifier.fillMaxWidth().height(34.dp)
        ) {
            Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("Browse Folder Videos", fontSize = 12.sp, color = Color.White)
        }
    }
}

/**
 * Compact inline Liquid Glass popover anchored above the Speed button (`0.05×` step + Pitch slider).
 */
@Composable
fun InlineSpeedPitchPopover(
    speed: Float,
    pitch: Float,
    overlayOpacity: Float,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(min = 270.dp, max = 350.dp)
            .liquidGlassCapsule(opacity = overlayOpacity.coerceIn(0.68f, 0.94f), shape = RoundedCornerShape(22.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Speed  ${String.format("%.2f×", speed)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onSpeedChange(1f); onPitchChange(1f) }) { Text("Reset", fontSize = 11.sp) }
                IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(0.7f), modifier = Modifier.size(16.dp))
                }
            }
        }
        Slider(
            value = speed.coerceIn(0.25f, 4f),
            onValueChange = { onSpeedChange(((it * 20f).roundToInt() / 20f).coerceIn(0.25f, 4f)) },
            valueRange = 0.25f..4f,
            steps = 74
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f).forEach { s ->
                val active = kotlin.math.abs(speed - s) < 0.02f
                Box(
                    modifier = Modifier
                        .liquidGlassActiveChip(active, Color.White, RoundedCornerShape(10.dp))
                        .clickable { onSpeedChange(s) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("${if (s % 1f == 0f) s.toInt() else s}×", color = Color.White, fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text("Pitch  ${String.format("%.2f×", pitch)}  (Sonic)", color = Color.White.copy(0.85f), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        Slider(
            value = pitch.coerceIn(0.5f, 2f),
            onValueChange = { onPitchChange(((it * 20f).roundToInt() / 20f).coerceIn(0.5f, 2f)) },
            valueRange = 0.5f..2f,
            steps = 29
        )
    }
}

/**
 * Compact inline Liquid Glass popover anchored above the Aspect Ratio button.
 */
@Composable
fun InlineAspectPopover(
    current: AspectRatioOption,
    currentZoom: Float,
    overlayOpacity: Float,
    onSelect: (AspectRatioOption) -> Unit,
    onResetZoom: () -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(min = 230.dp, max = 300.dp)
            .liquidGlassCapsule(opacity = overlayOpacity.coerceIn(0.68f, 0.94f), shape = RoundedCornerShape(22.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Aspect & Zoom (${(currentZoom * 100).roundToInt()}%)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
            IconButton(onClick = onDismiss, modifier = Modifier.size(22.dp)) {
                Icon(Icons.Rounded.Close, "Close", tint = Color.White.copy(0.7f), modifier = Modifier.size(16.dp))
            }
        }
        AspectRatioOption.entries.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { opt ->
                    val active = opt == current
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) Color.White.copy(0.22f) else Color.White.copy(0.08f))
                            .border(0.8.dp, if (active) Color.White.copy(0.55f) else Color.White.copy(0.14f), RoundedCornerShape(10.dp))
                            .clickable { onSelect(opt); onDismiss() }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(opt.label.substringBefore(' '), color = Color.White, fontSize = 11.5.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        TextButton(onClick = { onResetZoom(); onDismiss() }, modifier = Modifier.fillMaxWidth().height(32.dp)) {
            Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(14.dp), tint = Color.White)
            Spacer(Modifier.width(4.dp))
            Text("Reset Zoom to 100%", color = Color.White, fontSize = 11.5.sp)
        }
    }
}

/**
 * MX-Player-style Online Subtitle Search sheet: auto-filled cleaned title + language selector +
 * OpenSubtitles/Podnapisi search + one-tap direct download & instant player load.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineSubtitleSearchSheet(
    videoFileName: String,
    videoFilePath: String,
    preferredLang: String,
    onLoadedSubtitle: (fileName: String, format: String, content: String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var query by remember(videoFileName) { mutableStateOf(OnlineSubtitleClient.cleanSearchQuery(videoFileName)) }
    var selectedLang by remember(preferredLang) { mutableStateOf(OnlineSubtitleClient.toOpenSubLangCode(preferredLang)) }
    var loading by remember { mutableStateOf(false) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<OnlineSubtitleResult>>(emptyList()) }
    var searchedOnce by remember { mutableStateOf(false) }

    val runSearch: () -> Unit = {
        scope.launch {
            loading = true
            errorText = null
            searchedOnce = true
            val hash = OnlineSubtitleClient.computeOsdbHash(videoFilePath)
            val res = OnlineSubtitleClient.search(query, selectedLang, hash)
            loading = false
            res.onSuccess { results = it }
                .onFailure { errorText = it.message ?: "Search failed" }
        }
    }

    LaunchedEffect(Unit) {
        if (query.isNotBlank()) runSearch()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xEB151420),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudDownload, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Search Online Subtitles", style = MaterialTheme.typography.titleLarge)
            }

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Movie / Episode title") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = runSearch, enabled = !loading) {
                    Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp))
                }
            }

            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OnlineSubtitleClient.SUPPORTED_LANGUAGES.forEach { (code, name) ->
                    FilterChip(
                        selected = selectedLang == code,
                        onClick = { selectedLang = code; runSearch() },
                        label = { Text(name) }
                    )
                }
            }

            when {
                loading -> {
                    Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                errorText != null -> {
                    Text(errorText.orEmpty(), color = Color(0xFFFCA5A5), fontSize = 13.sp)
                }
                results.isEmpty() && searchedOnce -> {
                    Text(
                        "No subtitles found. Try shortening the title or switching language.",
                        color = Color.White.copy(0.68f),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }
                else -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        results.forEach { item ->
                            val isBusy = downloadingId == item.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(0.08f))
                                    .border(0.8.dp, Color.White.copy(0.14f), RoundedCornerShape(14.dp))
                                    .clickable(enabled = !isBusy) {
                                        downloadingId = item.id
                                        errorText = null
                                        scope.launch {
                                            val dl = OnlineSubtitleClient.downloadAndRead(context, item)
                                            downloadingId = null
                                            dl.onSuccess { (name, fmt, content) ->
                                                onLoadedSubtitle(name, fmt, content)
                                                onDismiss()
                                            }.onFailure {
                                                errorText = "Download failed: ${it.message}"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.fileName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${item.language} • .${item.format.uppercase()} • ${item.downloads} dl • ★ ${item.rating} • ${item.source}",
                                        color = Color.White.copy(0.62f),
                                        fontSize = 11.sp
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                if (isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.CloudDownload, "Download", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
