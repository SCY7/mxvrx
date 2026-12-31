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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FontDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.ui.AspectRatioFrameLayout
import com.mxvrx.player.core.BookmarkEntry
import com.mxvrx.player.core.DecoderChoice
import com.mxvrx.player.core.MediaRepository
import com.mxvrx.player.core.SubtitleFontStyle
import com.mxvrx.player.core.VideoChapter
import com.mxvrx.player.core.VideoFilterPreset
import kotlin.math.roundToInt

private val GLASS_SHEET_BG = Color(0xE8141222)
private val EQ_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
private val EQ_PRESETS = listOf(
    "flat" to "Flat",
    "bass_boost" to "Bass",
    "vocal" to "Vocal",
    "cinema" to "Cinema",
    "night_mode" to "Night",
    "rock" to "Rock",
    "treble" to "Treble",
    "classical" to "Classical"
)

private val SUB_TEXT_COLORS = listOf(
    0xFFFFFFFFL to "White",
    0xFFFFEB3BL to "Yellow",
    0xFF67E8F9L to "Cyan",
    0xFF86EFACL to "Green",
    0xFFFDA4AFL to "Rose"
)

private val SUB_BG_COLORS = listOf(
    0xFF000000L to "Black",
    0xFF1E1B4BL to "Indigo",
    0xFF18181BL to "Charcoal",
    0xFF0F172AL to "Slate",
    0xFF3F3F46L to "Gray"
)

enum class AspectRatioOption(
    val label: String,
    val subtitle: String,
    val resizeMode: Int,
    val customRatio: Float? = null
) {
    FIT("Fit Screen", "Preserve full video frame", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    CROP("Crop / Fill", "Zoom to eliminate black bars", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    STRETCH("Stretch", "Stretch frame to fill display", AspectRatioFrameLayout.RESIZE_MODE_FILL),
    R_16_9("16:9", "Standard widescreen", AspectRatioFrameLayout.RESIZE_MODE_FILL, 16f / 9f),
    R_18_9("18:9", "Modern 2:1 cinematic", AspectRatioFrameLayout.RESIZE_MODE_FILL, 18f / 9f),
    R_21_9("21:9", "Ultrawide cinema scope", AspectRatioFrameLayout.RESIZE_MODE_FILL, 21f / 9f),
    R_4_3("4:3", "Classic TV format", AspectRatioFrameLayout.RESIZE_MODE_FILL, 4f / 3f),
    R_1_1("1:1", "Square frame", AspectRatioFrameLayout.RESIZE_MODE_FILL, 1f)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AspectRatioSheet(
    current: AspectRatioOption,
    currentZoom: Float,
    onSelect: (AspectRatioOption) -> Unit,
    onResetZoom: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GLASS_SHEET_BG,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AspectRatio, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Aspect Ratio & Zoom", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { onResetZoom(); onDismiss() }) {
                    Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("${(currentZoom * 100).roundToInt()}% Reset")
                }
            }
            Text(
                "Pinch anytime to zoom in (400%) or zoom out (35%) like MX Player.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.65f)
            )
            Spacer(Modifier.height(4.dp))
            AspectRatioOption.entries.forEach { opt ->
                val selected = opt == current
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                            else Color.White.copy(alpha = 0.06f)
                        )
                        .border(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else Color.White.copy(0.08f),
                            RoundedCornerShape(14.dp)
                        )
                        .clickable { onSelect(opt); onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            opt.label,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White
                        )
                        Text(
                            opt.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                    if (selected) {
                        Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedPitchSheet(
    speed: Float,
    pitch: Float,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GLASS_SHEET_BG,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Speed, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Speed & Pitch Control", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = { onSpeedChange(1.0f); onPitchChange(1.0f) }) {
                    Text("Reset Both")
                }
            }

            // Speed with exact 0.05x increments
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Playback Speed", fontWeight = FontWeight.SemiBold)
                Text(
                    String.format("%.2f×", speed),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
            }
            Slider(
                value = speed.coerceIn(0.25f, 4.00f),
                onValueChange = { raw ->
                    val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.25f, 4.00f)
                    onSpeedChange(snapped)
                },
                valueRange = 0.25f..4.00f,
                steps = 74 // (4.00 - 0.25) / 0.05 - 1 = 74 exact 0.05x steps!
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { onSpeedChange((speed - 0.05f).coerceAtLeast(0.25f).let { (it * 20f).roundToInt() / 20f }) },
                    modifier = Modifier.weight(1f)
                ) { Text("-0.05×") }
                OutlinedButton(
                    onClick = { onSpeedChange(1.0f) },
                    modifier = Modifier.weight(1f)
                ) { Text("1.00×") }
                OutlinedButton(
                    onClick = { onSpeedChange((speed + 0.05f).coerceAtMost(4.00f).let { (it * 20f).roundToInt() / 20f }) },
                    modifier = Modifier.weight(1f)
                ) { Text("+0.05×") }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f, 4.0f).forEach { preset ->
                    FilterChip(
                        selected = kotlin.math.abs(speed - preset) < 0.02f,
                        onClick = { onSpeedChange(preset) },
                        label = { Text("${if (preset % 1f == 0f) preset.toInt() else preset}×") }
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))

            // Manual Pitch Control via Media3 SonicAudioProcessor
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Audio Pitch", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Sonic time-stretch keeps voices natural at 2×+",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(0.6f)
                    )
                }
                Text(
                    String.format("%.2f×", pitch),
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                )
            }
            Slider(
                value = pitch.coerceIn(0.50f, 2.00f),
                onValueChange = { raw ->
                    val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.50f, 2.00f)
                    onPitchChange(snapped)
                },
                valueRange = 0.50f..2.00f,
                steps = 29
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0.75f, 0.90f, 1.00f, 1.10f, 1.25f, 1.50f).forEach { p ->
                    FilterChip(
                        selected = kotlin.math.abs(pitch - p) < 0.02f,
                        onClick = { onPitchChange(p) },
                        label = { Text(String.format("%.2f×", p)) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecoderSheet(
    activeMode: DecoderChoice,
    reason: String,
    droppedFrames: Int,
    onSelect: (DecoderChoice) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GLASS_SHEET_BG,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Memory, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Decoder Engine", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Managed by Rust supervisor with automatic failover (HW → HW+ → SW).",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.65f)
            )
            Spacer(Modifier.height(16.dp))

            val descriptions = mapOf(
                DecoderChoice.AUTO to "Smart pick per container, codec & bit-depth",
                DecoderChoice.HW to "Zero-copy MediaCodec surface • Lowest battery",
                DecoderChoice.HW_PLUS to "Hybrid HW video + SW audio/subtitles • MKV/EAC3/DTS",
                DecoderChoice.SW to "Full software fallback • Max compatibility"
            )
            DecoderChoice.entries.forEach { choice ->
                val selected = choice == activeMode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                            else Color.White.copy(alpha = 0.06f)
                        )
                        .clickable { onSelect(choice); onDismiss() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            choice.label,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White
                        )
                        Text(
                            descriptions[choice].orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                    if (selected) {
                        Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
            Spacer(Modifier.height(10.dp))
            Text(
                "Active: ${activeMode.label} • $reason",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f)
            )
            Text(
                "Dropped video frames: $droppedFrames",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.5f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioEqSheet(
    audioTracks: List<TrackOption>,
    volumeBoostPercent: Float,
    maxBoostPercent: Int,
    eqPreset: String,
    eqBands: FloatArray,
    nightMode: Boolean,
    audioBalance: Float,
    pitch: Float,
    onSelectAudioTrack: (TrackOption) -> Unit,
    onBoostChange: (Float) -> Unit,
    onPresetSelect: (String) -> Unit,
    onBandChange: (Int, Float) -> Unit,
    onNightModeChange: (Boolean) -> Unit,
    onBalanceChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GLASS_SHEET_BG,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.GraphicEq, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Audio, Pitch & Rust 10-Band EQ", style = MaterialTheme.typography.titleLarge)
            }

            if (audioTracks.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Audio Tracks", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(0.75f))
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    audioTracks.forEach { t ->
                        FilterChip(
                            selected = t.selected,
                            onClick = { onSelectAudioTrack(t) },
                            label = { Text(t.label) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Volume Boost (Soft-Limiter)", fontWeight = FontWeight.SemiBold)
                Text(
                    "${volumeBoostPercent.toInt()}%",
                    color = if (volumeBoostPercent > 100f) Color(0xFFFBBF24) else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = volumeBoostPercent,
                onValueChange = onBoostChange,
                valueRange = 0f..maxBoostPercent.toFloat().coerceAtLeast(100f)
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Audio Pitch (Sonic Time-Stretch)", fontWeight = FontWeight.SemiBold)
                Text(String.format("%.2f×", pitch), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = pitch.coerceIn(0.50f, 2.00f),
                onValueChange = { onPitchChange(((it * 20f).roundToInt() / 20f).coerceIn(0.50f, 2.00f)) },
                valueRange = 0.50f..2.00f,
                steps = 29
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Nightlight, null, modifier = Modifier.size(18.dp), tint = Color(0xFF93C5FD))
                    Spacer(Modifier.width(8.dp))
                    Text("Night Mode (Boost quiet dialogue)")
                }
                Switch(checked = nightMode, onCheckedChange = onNightModeChange)
            }

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Stereo Balance")
                Text(
                    when {
                        audioBalance < -0.05f -> "L ${(-audioBalance * 100).toInt()}%"
                        audioBalance > 0.05f -> "R ${(audioBalance * 100).toInt()}%"
                        else -> "Center"
                    },
                    color = Color.White.copy(0.7f)
                )
            }
            Slider(value = audioBalance, onValueChange = onBalanceChange, valueRange = -1f..1f)

            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Equalizer, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Equalizer Presets", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EQ_PRESETS.forEach { (id, label) ->
                    FilterChip(
                        selected = eqPreset == id,
                        onClick = { onPresetSelect(id) },
                        label = { Text(label) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            EQ_LABELS.forEachIndexed { idx, freq ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${freq}Hz",
                        modifier = Modifier.width(46.dp),
                        fontSize = 11.sp,
                        color = Color.White.copy(0.75f)
                    )
                    Slider(
                        value = eqBands[idx],
                        onValueChange = { onBandChange(idx, it) },
                        valueRange = -12f..12f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        String.format("%+.0f", eqBands[idx]),
                        modifier = Modifier.width(30.dp),
                        fontSize = 11.sp,
                        textAlign = TextAlign.End,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubtitleSheet(
    embeddedTracks: List<TrackOption>,
    primaryExternalName: String?,
    secondaryExternalName: String?,
    primaryOffsetMs: Long,
    secondaryOffsetMs: Long,
    fontSizeSp: Float,
    bgOpacity: Float,
    bottomMarginDp: Int,
    textColorHex: Long,
    bgColorHex: Long,
    fontStyle: SubtitleFontStyle,
    backgroundRemoved: Boolean,
    customFontPath: String,
    outlineEnabled: Boolean,
    onSelectEmbedded: (TrackOption) -> Unit,
    onDisableEmbedded: () -> Unit,
    onPickExternalPrimary: () -> Unit,
    onPickExternalSecondary: () -> Unit,
    onOpenOnlineSearch: () -> Unit,
    onClearExternalPrimary: () -> Unit,
    onClearExternalSecondary: () -> Unit,
    onPrimaryOffsetChange: (Long) -> Unit,
    onSecondaryOffsetChange: (Long) -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onBgOpacityChange: (Float) -> Unit,
    onBackgroundRemovedChange: (Boolean) -> Unit,
    onBottomMarginChange: (Int) -> Unit,
    onTextColorChange: (Long) -> Unit,
    onBgColorChange: (Long) -> Unit,
    onFontStyleChange: (SubtitleFontStyle) -> Unit,
    onPickCustomFont: () -> Unit,
    onOutlineChange: (Boolean) -> Unit,
    onDialogueSeek: (forward: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GLASS_SHEET_BG,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ClosedCaption, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(10.dp))
                Text("Subtitles & Live Styling", style = MaterialTheme.typography.titleLarge)
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { onDismiss(); onOpenOnlineSearch() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Search Online Subtitles")
            }

            Spacer(Modifier.height(14.dp))
            Text("Embedded Tracks", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(0.75f))
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = embeddedTracks.none { it.selected },
                    onClick = onDisableEmbedded,
                    label = { Text("Off") }
                )
                embeddedTracks.forEach { t ->
                    FilterChip(
                        selected = t.selected,
                        onClick = { onSelectEmbedded(t) },
                        label = { Text(t.label) }
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text("External Dual Subtitles (Rust SRT / ASS / VTT)", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(0.75f))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onPickExternalPrimary, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(primaryExternalName?.take(12) ?: "Primary Sub")
                }
                OutlinedButton(onClick = onPickExternalSecondary, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.FolderOpen, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(secondaryExternalName?.take(12) ?: "Secondary Sub")
                }
            }
            if (primaryExternalName != null || secondaryExternalName != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (primaryExternalName != null) {
                        TextButton(onClick = onClearExternalPrimary) { Text("Clear Primary") }
                    }
                    if (secondaryExternalName != null) {
                        TextButton(onClick = onClearExternalSecondary) { Text("Clear Secondary") }
                    }
                }
            }

            if (primaryExternalName != null) {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onDialogueSeek(false) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.FastRewind, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Prev Line")
                    }
                    OutlinedButton(onClick = { onDialogueSeek(true) }, modifier = Modifier.weight(1f)) {
                        Text("Next Line")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Rounded.FastForward, null, modifier = Modifier.size(16.dp))
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("Primary Timing Offset: ${primaryOffsetMs} ms", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = { onPrimaryOffsetChange(primaryOffsetMs - 500) }) { Text("-500") }
                TextButton(onClick = { onPrimaryOffsetChange(primaryOffsetMs - 100) }) { Text("-100") }
                TextButton(onClick = { onPrimaryOffsetChange(0) }) { Text("Reset") }
                TextButton(onClick = { onPrimaryOffsetChange(primaryOffsetMs + 100) }) { Text("+100") }
                TextButton(onClick = { onPrimaryOffsetChange(primaryOffsetMs + 500) }) { Text("+500") }
            }

            if (secondaryExternalName != null) {
                Text("Secondary Timing Offset: ${secondaryOffsetMs} ms", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { onSecondaryOffsetChange(secondaryOffsetMs - 500) }) { Text("-500ms") }
                    TextButton(onClick = { onSecondaryOffsetChange(0) }) { Text("Reset") }
                    TextButton(onClick = { onSecondaryOffsetChange(secondaryOffsetMs + 500) }) { Text("+500ms") }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Color.White.copy(0.1f))

            Text("Appearance (applies to embedded & external)", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(0.75f))
            Spacer(Modifier.height(8.dp))

            Text("Font Size: ${fontSizeSp.toInt()} sp")
            Slider(value = fontSizeSp, onValueChange = onFontSizeChange, valueRange = 12f..38f)

            Text("Vertical Position (Bottom Margin): ${bottomMarginDp} dp")
            Slider(
                value = bottomMarginDp.toFloat(),
                onValueChange = { onBottomMarginChange(it.roundToInt()) },
                valueRange = 8f..220f
            )

            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text("Remove Background Box")
                    Text("Transparent behind text (use outline for contrast)", fontSize = 11.sp, color = Color.White.copy(0.6f))
                }
                Switch(checked = backgroundRemoved, onCheckedChange = onBackgroundRemovedChange)
            }

            if (!backgroundRemoved) {
                Text("Background Opacity: ${(bgOpacity * 100).toInt()}%")
                Slider(value = bgOpacity, onValueChange = onBgOpacityChange, valueRange = 0f..1.0f)

                Spacer(Modifier.height(6.dp))
                Text("Background Color", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SUB_BG_COLORS.forEach { (hex, _) ->
                        val selected = bgColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(if (selected) 2.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(0.4f), CircleShape)
                                .clickable { onBgColorChange(hex) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Text Color", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SUB_TEXT_COLORS.forEach { (hex, _) ->
                    val selected = textColorHex == hex
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(if (selected) 2.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(0.4f), CircleShape)
                            .clickable { onTextColorChange(hex) }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Font Style", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SubtitleFontStyle.entries.forEach { st ->
                    FilterChip(
                        selected = fontStyle == st,
                        onClick = { onFontStyleChange(st) },
                        label = { Text(st.label) }
                    )
                }
            }
            OutlinedButton(
                onClick = onPickCustomFont,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) {
                Icon(Icons.Rounded.FontDownload, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (customFontPath.isNotBlank()) "Replace Custom Font (.ttf/.otf)"
                    else "Import Custom Font (.ttf/.otf)"
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Outline / Drop Shadow")
                Switch(checked = outlineEnabled, onCheckedChange = onOutlineChange)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreToolsSheet(
    abLoopA: Long?,
    abLoopB: Long?,
    bookmarks: List<BookmarkEntry>,
    filterPreset: VideoFilterPreset,
    mirrored: Boolean,
    flippedVertical: Boolean,
    repeatMode: Int,
    autoPlayNext: Boolean,
    ambientMode: Boolean,
    backgroundPlay: Boolean,
    statsVisible: Boolean,
    sleepRemainingMin: Int?,
    sleepAtEndOfVideo: Boolean,
    canScreenshot: Boolean,
    infoText: String,
    onSetA: () -> Unit,
    onSetB: () -> Unit,
    onClearAb: () -> Unit,
    onAddBookmark: () -> Unit,
    onSeekBookmark: (Long) -> Unit,
    onFilterChange: (VideoFilterPreset) -> Unit,
    onToggleMirror: () -> Unit,
    onToggleFlipVertical: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAutoNext: () -> Unit,
    onToggleAmbient: () -> Unit,
    onToggleBackgroundPlay: () -> Unit,
    onToggleStats: () -> Unit,
    onScreenshot: () -> Unit,
    onSetSleepMinutes: (Int?) -> Unit,
    onSetSleepEndOfVideo: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GLASS_SHEET_BG,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Player Tools", style = MaterialTheme.typography.titleLarge)

            // A-B Loop
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Repeat, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("A-B Loop", fontWeight = FontWeight.SemiBold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSetA, modifier = Modifier.weight(1f)) {
                    Text(if (abLoopA != null) "A: ${MediaRepository.formatDuration(abLoopA)}" else "Set A")
                }
                OutlinedButton(onClick = onSetB, modifier = Modifier.weight(1f)) {
                    Text(if (abLoopB != null) "B: ${MediaRepository.formatDuration(abLoopB)}" else "Set B")
                }
                TextButton(onClick = onClearAb) { Text("Clear") }
            }

            // Bookmarks
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.BookmarkAdd, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Bookmarks (${bookmarks.size})", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onAddBookmark,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text("Pin Now", color = Color(0xFF140D24)) }
            }
            if (bookmarks.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    bookmarks.forEach { bm ->
                        FilterChip(
                            selected = false,
                            onClick = { onSeekBookmark(bm.positionMs); onDismiss() },
                            label = { Text("${bm.label} (${MediaRepository.formatDuration(bm.positionMs)})") }
                        )
                    }
                }
            }

            // Video Filter Presets
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Palette, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Picture Profile", fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoFilterPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = preset == filterPreset,
                        onClick = { onFilterChange(preset) },
                        label = { Text(preset.label) }
                    )
                }
            }

            // Sleep Timer (now with End of Video!)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Timer, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        sleepAtEndOfVideo -> "Sleep Timer (End of video)"
                        sleepRemainingMin != null -> "Sleep Timer (${sleepRemainingMin}m left)"
                        else -> "Sleep Timer"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = sleepRemainingMin == null && !sleepAtEndOfVideo,
                    onClick = { onSetSleepMinutes(null); onSetSleepEndOfVideo(false) },
                    label = { Text("Off") }
                )
                FilterChip(
                    selected = sleepAtEndOfVideo,
                    onClick = { onSetSleepMinutes(null); onSetSleepEndOfVideo(!sleepAtEndOfVideo) },
                    label = { Text("End of video") }
                )
                listOf(15, 30, 45, 60, 90).forEach { min ->
                    FilterChip(
                        selected = !sleepAtEndOfVideo && sleepRemainingMin == min,
                        onClick = { onSetSleepEndOfVideo(false); onSetSleepMinutes(min) },
                        label = { Text("${min}m") }
                    )
                }
            }

            // Quick toggles
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = backgroundPlay,
                    onClick = onToggleBackgroundPlay,
                    label = { Text("Background Play") }
                )
                FilterChip(
                    selected = ambientMode,
                    onClick = onToggleAmbient,
                    label = { Text("Ambient Glow") }
                )
                FilterChip(
                    selected = mirrored,
                    onClick = onToggleMirror,
                    leadingIcon = { Icon(Icons.Rounded.Flip, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Mirror") }
                )
                FilterChip(
                    selected = flippedVertical,
                    onClick = onToggleFlipVertical,
                    label = { Text("Flip V") }
                )
                FilterChip(
                    selected = repeatMode != 0,
                    onClick = onCycleRepeat,
                    leadingIcon = { Icon(Icons.Rounded.Loop, null, modifier = Modifier.size(16.dp)) },
                    label = {
                        Text(when (repeatMode) { 1 -> "Repeat 1"; 2 -> "Repeat All"; else -> "Repeat Off" })
                    }
                )
                FilterChip(
                    selected = autoPlayNext,
                    onClick = onToggleAutoNext,
                    label = { Text("Auto-Next") }
                )
                FilterChip(
                    selected = statsVisible,
                    onClick = onToggleStats,
                    leadingIcon = { Icon(Icons.Rounded.QueryStats, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Stats HUD") }
                )
                if (canScreenshot) {
                    FilterChip(
                        selected = false,
                        onClick = { onScreenshot(); onDismiss() },
                        label = { Text("Screenshot") }
                    )
                }
            }

            // Media Info box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(0.06f))
                    .padding(12.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(6.dp))
                        Text("Media Info", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(infoText, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(0.75f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderContentsSheet(
    folderName: String,
    videos: List<com.mxvrx.player.core.VideoItem>,
    currentUri: android.net.Uri,
    onSelectVideo: (com.mxvrx.player.core.VideoItem) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GLASS_SHEET_BG,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(folderName.ifBlank { "Current Folder" }, style = MaterialTheme.typography.titleLarge)
            Text(
                "${videos.size} files • Tap any video to switch immediately",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(0.65f)
            )
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                videos.forEachIndexed { idx, item ->
                    val isCurrent = item.uri == currentUri
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                else Color.White.copy(alpha = 0.06f)
                            )
                            .clickable { onSelectVideo(item); onDismiss() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${idx + 1}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.White.copy(0.5f),
                            modifier = Modifier.width(26.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.title,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isCurrent) MaterialTheme.colorScheme.primary else Color.White,
                                maxLines = 2
                            )
                            Text(
                                "${MediaRepository.formatDuration(item.durationMs)} • ${MediaRepository.formatSize(item.sizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(0.62f)
                            )
                        }
                        if (isCurrent) {
                            Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChaptersSheet(
    chapters: List<VideoChapter>,
    positionMs: Long,
    onJumpChapter: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = GLASS_SHEET_BG,
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Chapters (${chapters.size})", style = MaterialTheme.typography.titleLarge)
            if (chapters.isEmpty()) {
                Text(
                    "No embedded MKV/MP4, sidecar (.cue / .chapters.txt), or subtitle-derived chapters found yet. Load an external subtitle to auto-detect intro, outro & scenes.",
                    color = Color.White.copy(0.68f),
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                val srcLabel = when (chapters.firstOrNull()?.source) {
                    "subtitle" -> "Auto-detected from subtitle cues"
                    "sidecar" -> "Loaded from sidecar chapter file"
                    else -> "Embedded container chapters"
                }
                Text(srcLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(2.dp))
                chapters.forEachIndexed { idx, ch ->
                    val nextStart = chapters.getOrNull(idx + 1)?.startMs ?: Long.MAX_VALUE
                    val active = positionMs >= ch.startMs && positionMs < nextStart
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                else Color.White.copy(alpha = 0.06f)
                            )
                            .clickable { onJumpChapter(ch.startMs); onDismiss() }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            MediaRepository.formatDuration(ch.startMs),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(64.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                ch.title,
                                color = if (active) MaterialTheme.colorScheme.primary else Color.White,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                            if (ch.kind == "intro" || ch.kind == "outro") {
                                Text(
                                    if (ch.kind == "intro") "INTRO / OPENING" else "OUTRO / CREDITS",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFBBF24)
                                )
                            }
                        }
                        if (active) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
