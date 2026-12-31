package com.mxvrx.player.core

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class FileOpResult(val ok: Boolean, val message: String)

/**
 * Clean file management operations (Rename, Delete, Move, Copy, Share) supporting MediaStore
 * and direct filesystem paths gracefully without crashing on scoped storage restrictions.
 */
object FileOperations {

    fun shareVideo(context: Context, video: VideoItem) {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = video.mimeType.ifBlank { "video/*" }
                putExtra(Intent.EXTRA_STREAM, video.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share ${video.title}"))
        }
    }

    suspend fun renameVideo(context: Context, video: VideoItem, newBaseName: String): FileOpResult =
        withContext(Dispatchers.IO) {
            val sanitized = newBaseName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
            if (sanitized.isBlank()) return@withContext FileOpResult(false, "Invalid name")
            val ext = video.displayName.substringAfterLast('.', "")
            val fullName = if (ext.isNotBlank() && !sanitized.endsWith(".$ext", ignoreCase = true)) {
                "$sanitized.$ext"
            } else sanitized

            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fullName)
                }
                val rows = context.contentResolver.update(video.uri, values, null, null)
                if (rows > 0) {
                    return@withContext FileOpResult(true, "Renamed to $fullName")
                }
                val src = File(video.filePath)
                if (src.exists()) {
                    val dst = File(src.parentFile, fullName)
                    if (src.renameTo(dst)) {
                        return@withContext FileOpResult(true, "Renamed to $fullName")
                    }
                }
                FileOpResult(false, "Rename blocked by Android scoped storage")
            }.getOrElse { e ->
                FileOpResult(false, "Rename failed: ${e.message ?: "Permission denied"}")
            }
        }

    suspend fun deleteVideo(context: Context, video: VideoItem): FileOpResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val rows = context.contentResolver.delete(video.uri, null, null)
                if (rows > 0) return@withContext FileOpResult(true, "Deleted ${video.displayName}")
                val f = File(video.filePath)
                if (f.exists() && f.delete()) {
                    return@withContext FileOpResult(true, "Deleted ${video.displayName}")
                }
                FileOpResult(false, "Delete blocked by Android scoped storage")
            }.getOrElse { e ->
                FileOpResult(false, "Delete failed: ${e.message ?: "Permission denied"}")
            }
        }

    suspend fun copyVideo(context: Context, video: VideoItem, targetFolderPath: String): FileOpResult =
        withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val rel = targetFolderPath
                        .substringAfter("/storage/emulated/0/", "")
                        .trim('/')
                        .ifBlank { "Movies" } + "/"
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, "Copy_${video.displayName}")
                        put(MediaStore.Video.Media.MIME_TYPE, video.mimeType.ifBlank { "video/mp4" })
                        put(MediaStore.Video.Media.RELATIVE_PATH, rel)
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                    val destUri = context.contentResolver.insert(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        values
                    ) ?: return@withContext FileOpResult(false, "Could not create destination file")
                    context.contentResolver.openInputStream(video.uri)?.use { input ->
                        context.contentResolver.openOutputStream(destUri)?.use { output ->
                            input.copyTo(output, bufferSize = 64 * 1024)
                        }
                    } ?: return@withContext FileOpResult(false, "Could not read source video")
                    val ready = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                    context.contentResolver.update(destUri, ready, null, null)
                    FileOpResult(true, "Copied to $rel")
                } else {
                    val dstDir = File(targetFolderPath).apply { mkdirs() }
                    val dst = File(dstDir, "Copy_${video.displayName}")
                    context.contentResolver.openInputStream(video.uri)?.use { input ->
                        dst.outputStream().use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
                    }
                    FileOpResult(true, "Copied to ${dstDir.name}")
                }
            }.getOrElse { e ->
                FileOpResult(false, "Copy failed: ${e.message ?: "Error"}")
            }
        }

    suspend fun moveVideo(context: Context, video: VideoItem, targetFolderPath: String): FileOpResult =
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rel = targetFolderPath
                    .substringAfter("/storage/emulated/0/", "")
                    .trim('/')
                    .ifBlank { "Movies" } + "/"
                val updateTry = runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.RELATIVE_PATH, rel)
                    }
                    context.contentResolver.update(video.uri, values, null, null)
                }.getOrDefault(0)
                if (updateTry > 0) return@withContext FileOpResult(true, "Moved to $rel")
            }
            val copied = copyVideo(context, video, targetFolderPath)
            if (!copied.ok) return@withContext copied
            val deleted = deleteVideo(context, video)
            if (deleted.ok) FileOpResult(true, "Moved to ${File(targetFolderPath).name}")
            else FileOpResult(true, "Copied to ${File(targetFolderPath).name} (original kept by OS)")
        }

    suspend fun deleteFolder(context: Context, folder: VideoFolder): FileOpResult =
        withContext(Dispatchers.IO) {
            var count = 0
            for (v in folder.videos) {
                if (deleteVideo(context, v).ok) count++
            }
            if (count > 0) FileOpResult(true, "Deleted $count/${folder.videos.size} videos")
            else FileOpResult(false, "Could not delete folder contents")
        }

    suspend fun renameFolder(context: Context, folder: VideoFolder, newName: String): FileOpResult =
        withContext(Dispatchers.IO) {
            val clean = newName.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_")
            if (clean.isBlank()) return@withContext FileOpResult(false, "Invalid folder name")
            val dir = File(folder.path)
            val target = File(dir.parentFile, clean)
            runCatching {
                if (dir.exists() && dir.renameTo(target)) {
                    FileOpResult(true, "Folder renamed to $clean")
                } else {
                    FileOpResult(false, "Rename blocked by Android scoped storage")
                }
            }.getOrElse { e ->
                FileOpResult(false, "Rename failed: ${e.message ?: "Permission denied"}")
            }
        }
}
