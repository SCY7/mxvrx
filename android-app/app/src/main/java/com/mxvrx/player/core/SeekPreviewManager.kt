package com.mxvrx.player.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.abs

/**
 * OOM-safe hybrid disk + memory LRU seek preview cache (1 frame every 1–3 seconds).
 *
 * - Adaptive density via [SeekPhysics.adaptivePreviewIntervalMs]:
 *   - `< 20 min` -> 1 frame/sec (max 600 frames)
 *   - `20–90 min` -> 1 frame/2s (max 900 frames)
 *   - `90+ min` -> 1 frame/3s (max 1200 frames)
 * - Stores compact `384×216` JPEG files (q=68, ~7–11 KB) in a temp directory under `cacheDir`.
 * - Keeps a tiny 16-slot `RGB_565` in-memory LRU cache (~2.6 MB max) for instant 60fps dragging.
 * - Extracts frames **outward from the current playback position FIRST**, then fills the rest.
 * - Cleans up the temp disk directory when the video closes or switches.
 */
class SeekPreviewManager(private val context: Context) {

    private val lock = Any()
    private var activeUri: String = ""
    private var sessionDir: File? = null
    private var durationMs: Long = 0L
    private var intervalMs: Long = 2_000L
    private var slotCount: Int = 0
    private var cachedSlots = BooleanArray(0)
    private var startedForActive: Boolean = false

    private var targetWidth = 480
    private var targetHeight = 270
    private var jpegQuality = 70

    private val decodedCache = object : LruCache<Int, Bitmap>(14) {
        override fun sizeOf(key: Int, value: Bitmap): Int = 1
    }

    private val _cachedCountFlow = MutableStateFlow(0)
    val cachedCountFlow: StateFlow<Int> = _cachedCountFlow.asStateFlow()

    private val _totalSlotsFlow = MutableStateFlow(0)
    val totalSlotsFlow: StateFlow<Int> = _totalSlotsFlow.asStateFlow()

    val isCachingStarted: Boolean
        get() = synchronized(lock) { startedForActive }

    fun resetForVideo(uri: Uri, durationMsHint: Long, isLargeScreen: Boolean = false) {
        synchronized(lock) {
            clearDiskLocked()
            decodedCache.evictAll()
            val (w, h, q, lru) = previewProfile(isLargeScreen)
            targetWidth = w
            targetHeight = h
            jpegQuality = q
            decodedCache.resize(lru)
            activeUri = uri.toString()
            durationMs = durationMsHint.coerceAtLeast(0L)
            intervalMs = SeekPhysics.adaptivePreviewIntervalMs(durationMs)
            slotCount = computeSlotCount(durationMs)
            cachedSlots = BooleanArray(slotCount)
            startedForActive = false
            _cachedCountFlow.value = 0
            _totalSlotsFlow.value = slotCount
        }
    }

    fun updateDurationIfKnown(newDurationMs: Long) {
        if (newDurationMs <= 0L) return
        synchronized(lock) {
            if (durationMs <= 0L || abs(durationMs - newDurationMs) > 2_000L) {
                durationMs = newDurationMs
                if (!startedForActive) {
                    intervalMs = SeekPhysics.adaptivePreviewIntervalMs(newDurationMs)
                    slotCount = computeSlotCount(newDurationMs)
                    cachedSlots = BooleanArray(slotCount)
                    _totalSlotsFlow.value = slotCount
                }
            }
        }
    }

    /**
     * Triggers background extraction once (~1% continuous playback), prioritizing frames
     * closest to [anchorPositionMs] first so near-term scrubbing is immediately instant.
     */
    suspend fun startBackgroundCachingIfReady(
        uri: Uri,
        currentDurationMs: Long,
        anchorPositionMs: Long,
        isLargeScreen: Boolean = false
    ) {
        val key = uri.toString()
        if (key.startsWith("http://", ignoreCase = true) || key.startsWith("https://", ignoreCase = true)) {
            return
        }
        val (shouldStart, dir, total, anchorSlot) = synchronized(lock) {
            if (activeUri != key || startedForActive || currentDurationMs < 5_000L) {
                Quad(false, null, 0, 0)
            } else {
                val (w, h, q, lru) = previewProfile(isLargeScreen)
                targetWidth = w
                targetHeight = h
                jpegQuality = q
                decodedCache.resize(lru)
                durationMs = currentDurationMs
                intervalMs = SeekPhysics.adaptivePreviewIntervalMs(currentDurationMs)
                slotCount = computeSlotCount(currentDurationMs)
                cachedSlots = BooleanArray(slotCount)
                _totalSlotsFlow.value = slotCount
                startedForActive = true
                val d = createSessionDir(key)
                sessionDir = d
                val aSlot = if (slotCount > 1) {
                    ((anchorPositionMs.coerceIn(0L, currentDurationMs).toDouble() / currentDurationMs) * (slotCount - 1)).toInt()
                } else 0
                Quad(true, d, slotCount, aSlot)
            }
        }
        if (!shouldStart || dir == null || total <= 0) return

        coroutineScope {
            withContext(Dispatchers.IO) {
                val mmr = MediaMetadataRetriever()
                val opened = runCatching {
                    mmr.setDataSource(context, uri)
                    true
                }.getOrDefault(false)
                if (!opened) {
                    runCatching { mmr.release() }
                    return@withContext
                }
                try {
                    val order = buildCenterOutOrder(total, anchorSlot)
                    var extracted = 0
                    for (slot in order) {
                        if (!isActive || synchronized(lock) { activeUri != key }) break
                        val tsMs = ((slot.toDouble() / (total - 1).coerceAtLeast(1)) * currentDurationMs).toLong()
                        val slotFile = File(dir, "f_${slot}.jpg")
                        val ok = extractFrameToFile(mmr, tsMs, slotFile, targetWidth, targetHeight, jpegQuality)
                        if (ok) {
                            synchronized(lock) {
                                if (activeUri == key && slot < cachedSlots.size) {
                                    cachedSlots[slot] = true
                                    extracted++
                                    _cachedCountFlow.value = extracted
                                }
                            }
                        }
                        // Gentle yield so active video playback stays butter-smooth
                        delay(16)
                    }
                } catch (_: CancellationException) {
                    // Normal cancellation when video closes or switches
                } finally {
                    runCatching { mmr.release() }
                }
            }
        }
    }

    /**
     * Instantly returns the nearest cached preview frame from memory LRU or temp disk cache.
     */
    fun getNearestCachedFrame(positionMs: Long): Bitmap? {
        val (nearestSlot, file) = synchronized(lock) {
            val total = slotCount
            val dur = durationMs
            val dir = sessionDir ?: return null
            if (total <= 0 || dur <= 0L || cachedSlots.isEmpty()) return null
            val targetSlot = ((positionMs.coerceIn(0L, dur).toDouble() / dur) * (total - 1))
                .toInt().coerceIn(0, total - 1)

            val hit = findNearestSlot(cachedSlots, targetSlot) ?: return null
            hit to File(dir, "f_${hit}.jpg")
        }

        decodedCache.get(nearestSlot)?.takeIf { !it.isRecycled }?.let { return it }
        if (!file.exists()) return null
        val bmp = runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull() ?: return null
        decodedCache.put(nearestSlot, bmp)
        return bmp
    }

    private fun extractFrameToFile(
        mmr: MediaMetadataRetriever,
        tsMs: Long,
        dest: File,
        width: Int,
        height: Int,
        quality: Int
    ): Boolean {
        return runCatching {
            val us = tsMs.coerceAtLeast(0L) * 1000L
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                mmr.getScaledFrameAtTime(
                    us,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    width,
                    height
                )
            } else {
                mmr.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { full ->
                    val scaled = Bitmap.createScaledBitmap(full, width, height, true)
                    if (scaled !== full) full.recycle()
                    scaled
                }
            } ?: return@runCatching false

            FileOutputStream(dest).use { out ->
                raw.compress(Bitmap.CompressFormat.JPEG, quality, out)
            }
            raw.recycle()
            dest.exists() && dest.length() > 128L
        }.getOrDefault(false)
    }

    private fun createSessionDir(uriKey: String): File {
        val root = File(context.cacheDir, "mxg_seek_cache").apply {
            if (!exists()) mkdirs()
        }
        // Remove any stale session folders left over from crashes
        root.listFiles()?.forEach { old -> runCatching { old.deleteRecursively() } }
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(uriKey.toByteArray())
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return File(root, "s_$hash").apply { mkdirs() }
    }

    private fun clearDiskLocked() {
        runCatching { sessionDir?.deleteRecursively() }
        sessionDir = null
    }

    fun release() {
        synchronized(lock) {
            clearDiskLocked()
            activeUri = ""
            durationMs = 0L
            slotCount = 0
            cachedSlots = BooleanArray(0)
            startedForActive = false
            decodedCache.evictAll()
            _cachedCountFlow.value = 0
            _totalSlotsFlow.value = 0
        }
    }

    private data class Quad(val ok: Boolean, val dir: File?, val total: Int, val anchor: Int)

    data class PreviewProfile(val width: Int, val height: Int, val quality: Int, val lruSlots: Int)

    companion object {
        fun previewProfile(isLargeScreen: Boolean): PreviewProfile =
            if (isLargeScreen) PreviewProfile(width = 640, height = 360, quality = 72, lruSlots = 12)
            else PreviewProfile(width = 480, height = 270, quality = 70, lruSlots = 16)

        fun computeSlotCount(durationMs: Long): Int {
            if (durationMs < 5_000L) return 0
            val interval = SeekPhysics.adaptivePreviewIntervalMs(durationMs)
            val raw = (durationMs / interval).toInt() + 1
            val maxCap = when {
                durationMs < 20L * 60_000L -> 600
                durationMs < 90L * 60_000L -> 900
                else -> 1_200
            }
            return raw.coerceIn(10, maxCap)
        }

        fun findNearestSlot(slots: BooleanArray, target: Int): Int? {
            if (slots.isEmpty()) return null
            val safe = target.coerceIn(0, slots.lastIndex)
            if (slots[safe]) return safe
            for (d in 1..slots.size) {
                val l = safe - d
                if (l >= 0 && slots[l]) return l
                val r = safe + d
                if (r < slots.size && slots[r]) return r
            }
            return null
        }

        /**
         * Prioritizes a quick local window around [anchor] first, then outward in alternating order
         * so scrubbing near the current playback position is immediately populated while the rest fills.
         */
        fun buildCenterOutOrder(total: Int, anchor: Int): List<Int> {
            if (total <= 0) return emptyList()
            val safeAnchor = anchor.coerceIn(0, total - 1)
            val out = ArrayList<Int>(total)
            val added = BooleanArray(total)
            fun add(idx: Int) {
                if (idx in 0 until total && !added[idx]) {
                    added[idx] = true
                    out.add(idx)
                }
            }
            // 1. Immediate neighborhood around current playback position (±25 slots)
            add(safeAnchor)
            for (d in 1..25) {
                add(safeAnchor + d)
                add(safeAnchor - d)
            }
            // 2. Coarse full-timeline skeleton (every ~12th slot) for instant broad scrubbing
            val coarseStep = maxOf(2, total / 40)
            var i = 0
            while (i < total) {
                add(i)
                i += coarseStep
            }
            // 3. Fill every remaining slot outward from anchor
            for (d in 26 until total) {
                add(safeAnchor + d)
                add(safeAnchor - d)
            }
            return out
        }

        // Kept for backwards compatibility with existing unit tests
        fun buildProgressiveOrder(total: Int): List<Int> = buildCenterOutOrder(total, 0)
    }
}
