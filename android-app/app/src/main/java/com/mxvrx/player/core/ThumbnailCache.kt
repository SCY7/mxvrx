package com.mxvrx.player.core

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Persistent disk thumbnail cache for MXG.
 * Generates a crisp thumbnail ONCE per video file and reuses it across restarts.
 * Automatically invalidates only when file identity/size/date changes.
 */
object ThumbnailCache {
    private const val DIR_NAME = "mxg_persistent_thumbs"
    private const val THUMB_W = 640
    private const val THUMB_H = 360
    private val extractSemaphore = Semaphore(2)

    fun cacheKey(uri: String, filePath: String, sizeBytes: Long, dateAddedSec: Long): String {
        val raw = "$uri|$filePath|$sizeBytes|$dateAddedSec"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(16).joinToString("") { "%02x".format(it) }
    }

    fun getCacheFile(context: Context, video: VideoItem): File {
        val dir = File(context.cacheDir, DIR_NAME).apply { if (!exists()) mkdirs() }
        val key = cacheKey(video.uri.toString(), video.filePath, video.sizeBytes, video.dateAddedSec)
        return File(dir, "$key.jpg")
    }

    suspend fun getOrCreate(context: Context, video: VideoItem): File? = withContext(Dispatchers.IO) {
        val target = getCacheFile(context, video)
        if (target.exists() && target.length() > 512L) {
            return@withContext target
        }

        extractSemaphore.withPermit {
            // Re-check inside semaphore so duplicate cards never extract twice
            if (target.exists() && target.length() > 512L) return@withPermit target

            val bmp = extractBestFrame(context, video.uri, video.durationMs) ?: return@withPermit null
            val tmp = File(target.parentFile, "${target.name}.tmp")
            val ok = runCatching {
                FileOutputStream(tmp).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
                }
                bmp.recycle()
                if (tmp.exists() && tmp.length() > 256L) {
                    if (target.exists()) target.delete()
                    tmp.renameTo(target)
                } else {
                    tmp.delete()
                    false
                }
            }.getOrElse {
                runCatching { bmp.recycle() }
                runCatching { tmp.delete() }
                false
            }
            if (ok) target else null
        }
    }

    private fun extractBestFrame(context: Context, uri: Uri, durationMs: Long): Bitmap? {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            val realDurMs = if (durationMs > 0L) durationMs else {
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            }
            val sampleMs = when {
                realDurMs > 10_000L -> (realDurMs * 0.18).toLong()
                realDurMs > 1_000L -> realDurMs / 3L
                else -> 0L
            }
            val us = sampleMs * 1000L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                mmr.getScaledFrameAtTime(
                    us,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    THUMB_W,
                    THUMB_H
                )
            } else {
                mmr.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
                    val scaled = Bitmap.createScaledBitmap(raw, THUMB_W, THUMB_H, true)
                    if (scaled !== raw) raw.recycle()
                    scaled
                }
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    fun cacheSizeMb(context: Context): Float {
        val dir = File(context.cacheDir, DIR_NAME)
        if (!dir.exists()) return 0f
        val bytes = dir.listFiles()?.sumOf { it.length() } ?: 0L
        return bytes / (1024f * 1024f)
    }

    fun clearAll(context: Context) {
        runCatching {
            File(context.cacheDir, DIR_NAME).listFiles()?.forEach { it.delete() }
        }
    }
}
