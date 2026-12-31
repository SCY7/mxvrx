package com.mxvrx.player.core

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VideoItem(
    val id: Long,
    val uri: Uri,
    val title: String, // Always derived from actual filename (never embedded metadata TITLE!)
    val displayName: String,
    val filePath: String = "",
    val folderPath: String,
    val folderName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val dateAddedSec: Long,
    val isNew: Boolean,
    val badges: FormatBadges
)

data class VideoFolder(
    val path: String,
    val name: String,
    val videos: List<VideoItem>,
    val totalDurationMs: Long,
    val totalSizeBytes: Long,
    val newestDateSec: Long,
    val hasNew: Boolean,
    val emblem: String
)

class MediaRepository(private val context: Context) {

    suspend fun loadLibrary(settings: UserSettings): Pair<List<VideoFolder>, List<VideoItem>> =
        withContext(Dispatchers.IO) {
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }

            // Explicitly exclude MediaStore.Video.Media.TITLE so download sources/embedded tags
            // never replace the real filename!
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.WIDTH,
                MediaStore.Video.Media.HEIGHT,
                MediaStore.Video.Media.MIME_TYPE,
                MediaStore.Video.Media.DATE_ADDED,
                MediaStore.Video.Media.DATA
            )

            val nowSec = System.currentTimeMillis() / 1000L
            val newCutoffSec = nowSec - (settings.newBadgeHours.coerceAtLeast(1) * 3_600L)
            val minDurationMs = settings.minVideoDurationSec * 1_000L
            val minSizeBytes = settings.minVideoSizeMb * 1_048_576L
            val extFilter = settings.allowedExtensions.map { it.trim().lowercase(Locale.ROOT).trimStart('.') }.filter { it.isNotEmpty() }.toSet()
            val noMediaCache = mutableMapOf<String, Boolean>()
            val videos = mutableListOf<VideoItem>()

            runCatching {
                context.contentResolver.query(
                    collection,
                    projection,
                    null,
                    null,
                    "${MediaStore.Video.Media.DATE_ADDED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val wCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                    val hCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                    val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                    val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)

                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(idCol)
                        val filePath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else ""
                        val fsName = if (filePath.isNotBlank()) File(filePath).name else null
                        val displayName = cursor.getString(nameCol)?.takeIf { it.isNotBlank() }
                            ?: fsName?.takeIf { it.isNotBlank() }
                            ?: "Video_$id"
                        val folderPath = if (filePath.isNotBlank()) File(filePath).parent ?: "/Videos" else "/Videos"
                        val folderName = File(folderPath).name.ifBlank { "Internal Storage" }

                        // Hidden folders exclusion
                        if (folderPath in settings.hiddenFolders) continue

                        // Hidden files/folders (.dot prefix) filter
                        if (!settings.showHiddenFiles && (displayName.startsWith(".") || folderName.startsWith("."))) {
                            continue
                        }

                        // .nomedia support
                        if (settings.respectNoMedia && filePath.isNotBlank()) {
                            val hasNoMedia = noMediaCache.getOrPut(folderPath) {
                                runCatching { File(folderPath, ".nomedia").exists() }.getOrDefault(false)
                            }
                            if (hasNoMedia) continue
                        }

                        // Extension filter
                        if (extFilter.isNotEmpty()) {
                            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            if (ext !in extFilter) continue
                        }

                        val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                        val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                        if (minDurationMs > 0 && duration > 0 && duration < minDurationMs) continue
                        if (minSizeBytes > 0 && size > 0 && size < minSizeBytes) continue

                        val width = cursor.getInt(wCol).coerceAtLeast(0)
                        val height = cursor.getInt(hCol).coerceAtLeast(0)
                        val mime = cursor.getString(mimeCol) ?: "video/*"
                        val dateAdded = cursor.getLong(dateCol)
                        val uri = ContentUris.withAppendedId(collection, id)

                        // ALWAYS use real filename without extension (never embedded metadata TITLE!)
                        val actualTitle = displayName.substringBeforeLast('.').ifBlank { displayName }

                        val badges = MxvRxNative.detectFormatBadges(
                            filename = displayName,
                            width = width,
                            height = height
                        )
                        videos.add(
                            VideoItem(
                                id = id,
                                uri = uri,
                                title = actualTitle,
                                displayName = displayName,
                                filePath = filePath,
                                folderPath = folderPath,
                                folderName = folderName,
                                durationMs = duration,
                                sizeBytes = size,
                                width = width,
                                height = height,
                                mimeType = mime,
                                dateAddedSec = dateAdded,
                                isNew = dateAdded >= newCutoffSec,
                                badges = badges
                            )
                        )
                    }
                }
            }

            val folders = videos.groupBy { it.folderPath }.map { (path, items) ->
                val name = items.firstOrNull()?.folderName ?: "Videos"
                VideoFolder(
                    path = path,
                    name = name,
                    videos = items.sortedWith(naturalVideoComparator()),
                    totalDurationMs = items.sumOf { it.durationMs },
                    totalSizeBytes = items.sumOf { it.sizeBytes },
                    newestDateSec = items.maxOfOrNull { it.dateAddedSec } ?: 0L,
                    hasNew = items.any { it.isNew },
                    emblem = classifyEmblem(name, path)
                )
            }

            folders to videos
        }

    fun findMatchingLocalSubtitles(video: VideoItem): List<File> {
        if (video.filePath.isBlank()) return emptyList()
        val f = File(video.filePath)
        val dir = f.parentFile ?: return emptyList()
        if (!dir.exists() || !dir.canRead()) return emptyList()
        val base = f.nameWithoutExtension.lowercase(Locale.ROOT)
        val subExts = setOf("srt", "ass", "ssa", "vtt")
        return runCatching {
            dir.listFiles()?.filter { cand ->
                cand.isFile &&
                    cand.extension.lowercase(Locale.ROOT) in subExts &&
                    cand.nameWithoutExtension.lowercase(Locale.ROOT).startsWith(base)
            }?.sortedBy { it.name.lowercase(Locale.ROOT) } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun classifyEmblem(name: String, path: String): String {
        val l = "$name $path".lowercase(Locale.ROOT)
        return when {
            "download" in l -> "download"
            "camera" in l || "dcim" in l -> "camera"
            "movie" in l || "film" in l -> "movie"
            "screenshot" in l -> "screenshot"
            "whatsapp" in l -> "chat"
            "telegram" in l -> "telegram"
            "anime" in l || "series" in l || "tv" in l -> "tv"
            else -> "folder"
        }
    }

    companion object {
        fun naturalVideoComparator(): Comparator<VideoItem> = Comparator { a, b ->
            compareNatural(a.displayName, b.displayName)
        }

        fun sortVideos(videos: List<VideoItem>, order: SortOrder): List<VideoItem> = when (order) {
            SortOrder.NAME_ASC -> videos.sortedWith(naturalVideoComparator())
            SortOrder.NAME_DESC -> videos.sortedWith(naturalVideoComparator().reversed())
            SortOrder.DATE_DESC -> videos.sortedByDescending { it.dateAddedSec }
            SortOrder.DATE_ASC -> videos.sortedBy { it.dateAddedSec }
            SortOrder.SIZE_DESC -> videos.sortedByDescending { it.sizeBytes }
            SortOrder.SIZE_ASC -> videos.sortedBy { it.sizeBytes }
            SortOrder.DURATION_DESC -> videos.sortedByDescending { it.durationMs }
            SortOrder.DURATION_ASC -> videos.sortedBy { it.durationMs }
        }

        fun sortFolders(
            folders: List<VideoFolder>,
            order: FolderSortOrder,
            pinnedPaths: Set<String>
        ): List<VideoFolder> {
            val base: Comparator<VideoFolder> = when (order) {
                FolderSortOrder.NAME_ASC -> Comparator { a, b -> compareNatural(a.name, b.name) }
                FolderSortOrder.NAME_DESC -> Comparator { a, b -> compareNatural(b.name, a.name) }
                FolderSortOrder.COUNT_DESC -> compareByDescending { it.videos.size }
                FolderSortOrder.SIZE_DESC -> compareByDescending { it.totalSizeBytes }
                FolderSortOrder.DATE_DESC -> compareByDescending { it.newestDateSec }
            }
            return folders.sortedWith(compareByDescending<VideoFolder> { it.path in pinnedPaths }.then(base))
        }

        fun compareNatural(a: String, b: String): Int {
            var i = 0
            var j = 0
            while (i < a.length && j < b.length) {
                val ac = a[i]
                val bc = b[j]
                if (ac.isDigit() && bc.isDigit()) {
                    var iEnd = i
                    while (iEnd < a.length && a[iEnd].isDigit()) iEnd++
                    var jEnd = j
                    while (jEnd < b.length && b[jEnd].isDigit()) jEnd++
                    val asTrim = a.substring(i, iEnd).trimStart('0')
                    val bsTrim = b.substring(j, jEnd).trimStart('0')
                    val cmp = asTrim.length.compareTo(bsTrim.length).takeIf { it != 0 }
                        ?: asTrim.compareTo(bsTrim)
                    if (cmp != 0) return cmp
                    i = iEnd
                    j = jEnd
                } else {
                    val cmp = ac.lowercaseChar().compareTo(bc.lowercaseChar())
                    if (cmp != 0) return cmp
                    i++
                    j++
                }
            }
            return a.length.compareTo(b.length)
        }

        fun formatDuration(ms: Long): String {
            if (ms <= 0) return "0:00"
            val totalSec = ms / 1000
            val h = totalSec / 3600
            val m = (totalSec % 3600) / 60
            val s = totalSec % 60
            return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s)
            else String.format(Locale.ROOT, "%d:%02d", m, s)
        }

        fun formatSize(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return String.format(Locale.ROOT, "%.1f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024) return String.format(Locale.ROOT, "%.1f MB", mb)
            return String.format(Locale.ROOT, "%.2f GB", mb / 1024.0)
        }

        fun formatDateShort(epochSec: Long): String {
            if (epochSec <= 0) return ""
            return SimpleDateFormat("MMM d, yyyy", Locale.ROOT).format(Date(epochSec * 1000L))
        }
    }
}
