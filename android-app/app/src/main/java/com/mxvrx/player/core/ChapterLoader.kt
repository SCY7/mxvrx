package com.mxvrx.player.core

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.ChapterFrame
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

data class VideoChapter(
    val title: String,
    val startMs: Long,
    val endMs: Long = 0L,
    val kind: String = "chapter", // chapter, intro, outro, scene
    val source: String = "embedded" // embedded, sidecar, subtitle
)

/**
 * Loads chapters from multiple real sources so chapters and skip markers reliably appear:
 * 1. Embedded MKV EBML `Chapters` (`ChapterAtom` / `ChapterTimeStart` / `ChapString`)
 * 2. Embedded MP4 `moov/udta/chpl` chapter list
 * 3. Media3 ID3 `ChapterFrame` metadata
 * 4. Sidecar `.chapters.txt` / `.cue` files
 * 5. Subtitle-derived intro/outro & scene chapters from the Rust core
 */
object ChapterLoader {

    @OptIn(UnstableApi::class)
    fun fromMedia3Metadata(metadata: Metadata): List<VideoChapter> {
        val list = mutableListOf<VideoChapter>()
        for (i in 0 until metadata.length()) {
            val entry = metadata.get(i)
            if (entry is ChapterFrame) {
                var title = entry.chapterId
                for (j in 0 until entry.subFrameCount) {
                    val sub = entry.getSubFrame(j)
                    if (sub is androidx.media3.extractor.metadata.id3.TextInformationFrame && sub.id == "TIT2") {
                        title = sub.values.firstOrNull()?.takeIf { it.isNotBlank() } ?: title
                    }
                }
                val t = title.ifBlank { "Chapter ${list.size + 1}" }
                list.add(
                    VideoChapter(
                        title = t,
                        startMs = entry.startTimeMs.toLong().coerceAtLeast(0L),
                        endMs = entry.endTimeMs.toLong().coerceAtLeast(0L),
                        kind = classifyChapterKind(t),
                        source = "embedded"
                    )
                )
            }
        }
        return list.sortedBy { it.startMs }
    }

    fun loadAllEmbedded(context: Context, uri: Uri, filePath: String?): List<VideoChapter> {
        // Prefer direct RandomAccessFile when local path is readable (fastest, supports SeekHead at end).
        if (!filePath.isNullOrBlank()) {
            val f = File(filePath)
            if (f.exists() && f.canRead() && f.length() > 64) {
                val lower = f.extension.lowercase()
                val parsed = runCatching {
                    RandomAccessFile(f, "r").use { raf ->
                        when (lower) {
                            "mkv", "webm", "mka" -> parseMkvChapters(raf)
                            "mp4", "m4v", "mov", "m4a" -> parseMp4ChplChapters(raf)
                            else -> {
                                val head = ByteArray(12)
                                if (raf.read(head) >= 8) {
                                    raf.seek(0)
                                    when {
                                        head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() &&
                                            head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte() -> parseMkvChapters(raf)
                                        String(head, 4, 4, StandardCharsets.US_ASCII) == "ftyp" -> parseMp4ChplChapters(raf)
                                        else -> emptyList()
                                    }
                                } else emptyList()
                            }
                        }
                    }
                }.getOrDefault(emptyList())
                if (parsed.isNotEmpty()) return parsed
            }
        }

        // Content URI fallback via ParcelFileDescriptor (works on Scoped Storage / SAF).
        if (uri.scheme == "content") {
            return runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use { fis ->
                        val ch = fis.channel
                        val header = ByteBuffer.allocate(16)
                        if (ch.read(header) < 8) return@use emptyList()
                        val bytes = header.array()
                        if (bytes[0] == 0x1A.toByte() && bytes[1] == 0x45.toByte() &&
                            bytes[2] == 0xDF.toByte() && bytes[3] == 0xA3.toByte()
                        ) {
                            parseMkvChaptersFromChannel(ch)
                        } else if (String(bytes, 4, 4, StandardCharsets.US_ASCII) == "ftyp") {
                            parseMp4ChplFromChannel(ch)
                        } else emptyList()
                    }
                } ?: emptyList()
            }.getOrDefault(emptyList())
        }
        return emptyList()
    }

    fun fromSubtitleAnalysis(analysis: SubtitleAnalysis): List<VideoChapter> {
        return analysis.chapters.map {
            VideoChapter(
                title = it.title,
                startMs = it.startMs.coerceAtLeast(0L),
                endMs = it.endMs.coerceAtLeast(0L),
                kind = it.kind,
                source = "subtitle"
            )
        }
    }

    fun loadSidecarChapters(videoPath: String): List<VideoChapter> {
        if (videoPath.isBlank()) return emptyList()
        val f = File(videoPath)
        val base = f.path.substringBeforeLast('.')
        val txtCandidates = listOf(File("$base.chapters.txt"), File("$base.txt"))
        for (cand in txtCandidates) {
            if (cand.exists() && cand.canRead()) {
                val parsed = parseChaptersText(runCatching { cand.readText() }.getOrDefault(""))
                if (parsed.isNotEmpty()) return parsed
            }
        }
        val cueFile = File("$base.cue")
        if (cueFile.exists() && cueFile.canRead()) {
            val parsed = parseCueChapters(runCatching { cueFile.readText() }.getOrDefault(""))
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    fun parseChaptersText(text: String): List<VideoChapter> {
        val times = mutableMapOf<String, Long>()
        val names = mutableMapOf<String, String>()
        val rx = Regex("^CHAPTER(\\d+)(NAME)?=(.+)$")
        for (raw in text.lines()) {
            val m = rx.matchEntire(raw.trim()) ?: continue
            val id = m.groupValues[1]
            if (m.groupValues[2] == "NAME") {
                names[id] = m.groupValues[3].trim()
            } else {
                parseTimestampMs(m.groupValues[3].trim())?.let { times[id] = it }
            }
        }
        return times.entries.sortedBy { it.value }.mapIndexed { idx, (id, ms) ->
            val t = names[id]?.ifBlank { null } ?: "Chapter ${idx + 1}"
            VideoChapter(
                title = t,
                startMs = ms,
                kind = classifyChapterKind(t),
                source = "sidecar"
            )
        }
    }

    fun parseCueChapters(cue: String): List<VideoChapter> {
        val chapters = mutableListOf<VideoChapter>()
        var pendingTitle: String? = null
        for (raw in cue.lines()) {
            val line = raw.trim()
            if (line.startsWith("TITLE ", ignoreCase = true)) {
                pendingTitle = line.substringAfter(' ').trim().trim('"')
            } else if (line.startsWith("INDEX 01", ignoreCase = true)) {
                val ts = line.substringAfter("01").trim()
                val parts = ts.split(':')
                if (parts.size == 3) {
                    val m = parts[0].toLongOrNull() ?: 0L
                    val s = parts[1].toLongOrNull() ?: 0L
                    val frames = parts[2].toLongOrNull() ?: 0L
                    val ms = (m * 60 + s) * 1000L + (frames * 1000L / 75L)
                    val t = pendingTitle ?: "Track ${chapters.size + 1}"
                    chapters.add(
                        VideoChapter(
                            title = t,
                            startMs = ms,
                            kind = classifyChapterKind(t),
                            source = "sidecar"
                        )
                    )
                    pendingTitle = null
                }
            }
        }
        return chapters.sortedBy { it.startMs }
    }

    fun classifyChapterKind(title: String): String {
        val l = title.lowercase()
        return when {
            l.contains("intro") || l.contains("opening") || l == "op" || l.startsWith("op ") || l.contains(" op") -> "intro"
            l.contains("outro") || l.contains("ending") || l.contains("credit") || l == "ed" || l.startsWith("ed ") || l.contains(" ed") -> "outro"
            else -> "chapter"
        }
    }

    // ---- Binary MKV EBML Chapters scanner (bounded read for fast playback startup) ----
    private val MKV_CHAPTERS_ID = byteArrayOf(0x10, 0x43, 0xA7.toByte(), 0x70)

    private fun parseMkvChapters(raf: RandomAccessFile): List<VideoChapter> {
        val len = raf.length()
        val headSize = minOf(len, 512L * 1024L).toInt()
        val head = ByteArray(headSize)
        raf.seek(0)
        raf.readFully(head)
        parseMkvChaptersInBuffer(head)?.let { return it }
        // Many muxers place Chapters at the end of the file (near Cues/Tags).
        if (len > headSize) {
            val tailSize = minOf(len - headSize, 512L * 1024L).toInt()
            val tail = ByteArray(tailSize)
            raf.seek(len - tailSize)
            raf.readFully(tail)
            parseMkvChaptersInBuffer(tail)?.let { return it }
        }
        return emptyList()
    }

    private fun parseMkvChaptersFromChannel(ch: java.nio.channels.FileChannel): List<VideoChapter> {
        val len = ch.size()
        val headSize = minOf(len, 512L * 1024L).toInt()
        val headBuf = ByteBuffer.allocate(headSize)
        ch.position(0)
        while (headBuf.hasRemaining() && ch.read(headBuf) > 0) Unit
        parseMkvChaptersInBuffer(headBuf.array())?.let { return it }
        if (len > headSize) {
            val tailSize = minOf(len - headSize, 512L * 1024L).toInt()
            val tailBuf = ByteBuffer.allocate(tailSize)
            ch.position(len - tailSize)
            while (tailBuf.hasRemaining() && ch.read(tailBuf) > 0) Unit
            parseMkvChaptersInBuffer(tailBuf.array())?.let { return it }
        }
        return emptyList()
    }

    internal fun parseMkvChaptersInBuffer(buf: ByteArray): List<VideoChapter>? {
        var idx = 0
        while (idx <= buf.size - 8) {
            if (buf[idx] == MKV_CHAPTERS_ID[0] &&
                buf[idx + 1] == MKV_CHAPTERS_ID[1] &&
                buf[idx + 2] == MKV_CHAPTERS_ID[2] &&
                buf[idx + 3] == MKV_CHAPTERS_ID[3]
            ) {
                val (size, hdrLen) = readEbmlVint(buf, idx + 4) ?: return null
                val start = idx + 4 + hdrLen
                if (size > 0 && start + size <= buf.size) {
                    val atoms = parseEbmlChaptersPayload(buf, start, (start + size).toInt())
                    if (atoms.isNotEmpty()) return atoms.sortedBy { it.startMs }
                }
            }
            idx++
        }
        return null
    }

    private fun parseEbmlChaptersPayload(buf: ByteArray, start: Int, end: Int): List<VideoChapter> {
        val out = mutableListOf<VideoChapter>()
        var pos = start
        while (pos < end - 2) {
            val id = readEbmlId(buf, pos, end) ?: break
            val (size, sLen) = readEbmlVint(buf, pos + id.second) ?: break
            val dataStart = pos + id.second + sLen
            val dataEnd = (dataStart + size).toInt().coerceAtMost(end)
            if (dataStart > end || dataEnd < dataStart) break
            when (id.first) {
                0x45B9 -> { // EditionEntry
                    out.addAll(parseEbmlChaptersPayload(buf, dataStart, dataEnd))
                }
                0xB6 -> { // ChapterAtom
                    val atom = parseChapterAtom(buf, dataStart, dataEnd)
                    if (atom != null) out.add(atom)
                }
            }
            pos = dataEnd
        }
        return out
    }

    private fun parseChapterAtom(buf: ByteArray, start: Int, end: Int): VideoChapter? {
        var pos = start
        var timeStartNs: Long? = null
        var timeEndNs = 0L
        var title: String? = null
        while (pos < end - 2) {
            val id = readEbmlId(buf, pos, end) ?: break
            val (size, sLen) = readEbmlVint(buf, pos + id.second) ?: break
            val dataStart = pos + id.second + sLen
            val dataEnd = (dataStart + size).toInt().coerceAtMost(end)
            if (dataStart > end || dataEnd < dataStart) break
            when (id.first) {
                0x91 -> timeStartNs = readBigEndianLong(buf, dataStart, dataEnd - dataStart)
                0x92 -> timeEndNs = readBigEndianLong(buf, dataStart, dataEnd - dataStart)
                0x80 -> { // ChapterDisplay
                    val dTitle = parseChapterDisplay(buf, dataStart, dataEnd)
                    if (!dTitle.isNullOrBlank()) title = dTitle
                }
            }
            pos = dataEnd
        }
        val tsMs = (timeStartNs ?: return null) / 1_000_000L
        val endMs = if (timeEndNs > 0L) timeEndNs / 1_000_000L else 0L
        val label = title?.trim()?.ifBlank { null } ?: "Chapter"
        return VideoChapter(
            title = label,
            startMs = tsMs.coerceAtLeast(0L),
            endMs = endMs.coerceAtLeast(0L),
            kind = classifyChapterKind(label),
            source = "embedded"
        )
    }

    private fun parseChapterDisplay(buf: ByteArray, start: Int, end: Int): String? {
        var pos = start
        while (pos < end - 2) {
            val id = readEbmlId(buf, pos, end) ?: break
            val (size, sLen) = readEbmlVint(buf, pos + id.second) ?: break
            val dataStart = pos + id.second + sLen
            val dataEnd = (dataStart + size).toInt().coerceAtMost(end)
            if (dataStart > end || dataEnd < dataStart) break
            if (id.first == 0x85) { // ChapString
                return String(buf, dataStart, dataEnd - dataStart, StandardCharsets.UTF_8)
            }
            pos = dataEnd
        }
        return null
    }

    private fun readEbmlId(buf: ByteArray, pos: Int, end: Int): Pair<Int, Int>? {
        if (pos >= end) return null
        val first = buf[pos].toInt() and 0xFF
        val len = when {
            (first and 0x80) != 0 -> 1
            (first and 0x40) != 0 -> 2
            (first and 0x20) != 0 -> 3
            (first and 0x10) != 0 -> 4
            else -> return null
        }
        if (pos + len > end) return null
        var value = 0
        for (i in 0 until len) value = (value shl 8) or (buf[pos + i].toInt() and 0xFF)
        return value to len
    }

    private fun readEbmlVint(buf: ByteArray, pos: Int): Pair<Long, Int>? {
        if (pos >= buf.size) return null
        val first = buf[pos].toInt() and 0xFF
        var mask = 0x80
        var len = 1
        while (len <= 8 && (first and mask) == 0) {
            mask = mask shr 1
            len++
        }
        if (len > 8 || pos + len > buf.size) return null
        var value = (first and (mask - 1)).toLong()
        for (i in 1 until len) value = (value shl 8) or (buf[pos + i].toLong() and 0xFFL)
        return value to len
    }

    private fun readBigEndianLong(buf: ByteArray, start: Int, count: Int): Long {
        var out = 0L
        for (i in 0 until count.coerceAtMost(8)) {
            out = (out shl 8) or (buf[start + i].toLong() and 0xFFL)
        }
        return out
    }

    // ---- Binary MP4 `chpl` Nero chapter list scanner ----
    private val MP4_CHPL_TAG = byteArrayOf('c'.code.toByte(), 'h'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte())

    private fun parseMp4ChplChapters(raf: RandomAccessFile): List<VideoChapter> {
        val len = raf.length()
        val headSize = minOf(len, 512L * 1024L).toInt()
        val head = ByteArray(headSize)
        raf.seek(0)
        raf.readFully(head)
        parseMp4ChplInBuffer(head)?.let { return it }
        if (len > headSize) {
            val tailSize = minOf(len - headSize, 1024L * 1024L).toInt()
            val tail = ByteArray(tailSize)
            raf.seek(len - tailSize)
            raf.readFully(tail)
            parseMp4ChplInBuffer(tail)?.let { return it }
        }
        return emptyList()
    }

    private fun parseMp4ChplFromChannel(ch: java.nio.channels.FileChannel): List<VideoChapter> {
        val len = ch.size()
        val headSize = minOf(len, 512L * 1024L).toInt()
        val headBuf = ByteBuffer.allocate(headSize)
        ch.position(0)
        while (headBuf.hasRemaining() && ch.read(headBuf) > 0) Unit
        parseMp4ChplInBuffer(headBuf.array())?.let { return it }
        if (len > headSize) {
            val tailSize = minOf(len - headSize, 1024L * 1024L).toInt()
            val tailBuf = ByteBuffer.allocate(tailSize)
            ch.position(len - tailSize)
            while (tailBuf.hasRemaining() && ch.read(tailBuf) > 0) Unit
            parseMp4ChplInBuffer(tailBuf.array())?.let { return it }
        }
        return emptyList()
    }

    internal fun parseMp4ChplInBuffer(buf: ByteArray): List<VideoChapter>? {
        var i = 4
        while (i <= buf.size - 16) {
            if (buf[i] == MP4_CHPL_TAG[0] &&
                buf[i + 1] == MP4_CHPL_TAG[1] &&
                buf[i + 2] == MP4_CHPL_TAG[2] &&
                buf[i + 3] == MP4_CHPL_TAG[3]
            ) {
                val boxSize = ByteBuffer.wrap(buf, i - 4, 4).order(ByteOrder.BIG_ENDIAN).int
                if (boxSize in 16..(buf.size - (i - 4))) {
                    val bodyStart = i + 4
                    val bodyEnd = i - 4 + boxSize
                    val version = buf[bodyStart].toInt() and 0xFF
                    var p = bodyStart + 4 // version(1) + flags(3)
                    if (version == 1) p += 4 // reserved(4)
                    if (p >= bodyEnd) return null
                    val count = buf[p].toInt() and 0xFF
                    p += 1
                    val out = mutableListOf<VideoChapter>()
                    repeat(count.coerceAtMost(200)) {
                        if (p + 9 > bodyEnd) return@repeat
                        val start100ns = ByteBuffer.wrap(buf, p, 8).order(ByteOrder.BIG_ENDIAN).long
                        val nameLen = buf[p + 8].toInt() and 0xFF
                        p += 9
                        if (p + nameLen > bodyEnd) return@repeat
                        val name = String(buf, p, nameLen, StandardCharsets.UTF_8).trim()
                        p += nameLen
                        val ms = (start100ns / 10_000L).coerceAtLeast(0L)
                        val label = name.ifBlank { "Chapter ${out.size + 1}" }
                        out.add(
                            VideoChapter(
                                title = label,
                                startMs = ms,
                                kind = classifyChapterKind(label),
                                source = "embedded"
                            )
                        )
                    }
                    if (out.isNotEmpty()) return out.sortedBy { it.startMs }
                }
            }
            i++
        }
        return null
    }

    private fun parseTimestampMs(raw: String): Long? {
        val clean = raw.replace(',', '.')
        val parts = clean.split(':')
        if (parts.size != 3) return null
        val h = parts[0].toLongOrNull() ?: return null
        val m = parts[1].toLongOrNull() ?: return null
        val secParts = parts[2].split('.')
        val s = secParts[0].toLongOrNull() ?: return null
        val ms = secParts.getOrNull(1)?.take(3)?.padEnd(3, '0')?.toLongOrNull() ?: 0L
        return ((h * 3600) + (m * 60) + s) * 1000L + ms
    }
}
