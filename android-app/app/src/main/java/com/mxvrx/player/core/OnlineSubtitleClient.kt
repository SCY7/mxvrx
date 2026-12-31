package com.mxvrx.player.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream

data class OnlineSubtitleResult(
    val id: String,
    val fileName: String,
    val language: String,
    val format: String,
    val downloads: Int,
    val rating: String,
    val downloadUrl: String,
    val source: String
)

/**
 * MX-Player-style online subtitle search & direct download client.
 * Queries public key-free endpoints (OpenSubtitles legacy REST + SubDL public fallback),
 * caches downloaded subtitles under `cacheDir/mxg_online_subs/`, and returns decoded text
 * so PlayerScreen loads them immediately without interrupting playback.
 */
object OnlineSubtitleClient {

    private const val USER_AGENT = "TemporaryUserAgent"

    val SUPPORTED_LANGUAGES = listOf(
        "eng" to "English",
        "hin" to "Hindi",
        "spa" to "Spanish",
        "fra" to "French",
        "deu" to "German",
        "jpn" to "Japanese",
        "kor" to "Korean",
        "chi" to "Chinese",
        "ara" to "Arabic",
        "por" to "Portuguese",
        "rus" to "Russian",
        "ita" to "Italian",
        "tam" to "Tamil",
        "tel" to "Telugu",
        "mal" to "Malayalam"
    )

    fun toOpenSubLangCode(preferred: String?): String {
        val canon = LanguageMatcher.canonicalize(preferred) ?: return "eng"
        return when (canon) {
            "en" -> "eng"
            "hi" -> "hin"
            "es" -> "spa"
            "fr" -> "fra"
            "de" -> "deu"
            "ja" -> "jpn"
            "ko" -> "kor"
            "zh" -> "chi"
            "ar" -> "ara"
            "pt" -> "por"
            "ru" -> "rus"
            "it" -> "ita"
            "ta" -> "tam"
            "te" -> "tel"
            "ml" -> "mal"
            else -> if (canon.length == 3) canon else "eng"
        }
    }

    fun cleanSearchQuery(fileName: String): String {
        val base = fileName
            .substringBeforeLast('.')
            .replace(Regex("\\[.*?\\]|\\(.*?\\)"), " ")
            .replace(Regex("[._]+"), " ")
            .trim()
        // Cut at first release tag (year followed by metadata, resolution, codec, source, or -GROUP)
        val cutMatch = Regex(
            "\\s+(?:(?:19|20)\\d{2}\\b|\\b(?:2160p|1080p|720p|480p|4k|uhd|hdr10?|dovi|dv|sdr|web[- ]?dl|webrip|bluray|bdrip|brrip|hdrip|x264|x265|hevc|h264|h265|10bit|aac|ac3|eac3|dts|truehd|atmos|ddp5\\.?1?|ddp|remux)\\b).*",
            RegexOption.IGNORE_CASE
        ).replace(base, "")
        val cleaned = cutMatch
            .replace(Regex("-[A-Za-z0-9]+$"), "")
            .replace(Regex("-+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.ifBlank { base.replace(Regex("\\s+"), " ").trim() }
    }

    /**
     * Computes the standard 64-bit OpenSubtitles hash for local files >= 128 KB.
     */
    fun computeOsdbHash(filePath: String): String? {
        if (filePath.isBlank()) return null
        return runCatching {
            val f = File(filePath)
            if (!f.exists() || !f.canRead() || f.length() < 131072L) return null
            val chunk = 65536
            val size = f.length()
            var hash = size
            FileInputStream(f).use { fis ->
                val buf = ByteArray(chunk)
                val headRead = fis.read(buf)
                if (headRead < chunk) return null
                hash += sumLittleEndianLongs(buf)
                val skip = (size - chunk * 2L).coerceAtLeast(0L)
                fis.channel.position(chunk + skip)
                val tailRead = fis.read(buf)
                if (tailRead < chunk) return null
                hash += sumLittleEndianLongs(buf)
            }
            String.format("%016x", hash)
        }.getOrNull()
    }

    private fun sumLittleEndianLongs(buf: ByteArray): Long {
        val bb = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)
        var sum = 0L
        while (bb.remaining() >= 8) sum += bb.long
        return sum
    }

    suspend fun search(
        query: String,
        langCode3: String,
        fileHash: String? = null
    ): Result<List<OnlineSubtitleResult>> = withContext(Dispatchers.IO) {
        val cleanQ = query.trim()
        if (cleanQ.isBlank() && fileHash.isNullOrBlank()) {
            return@withContext Result.success(emptyList())
        }

        // 1. Try OpenSubtitles legacy REST public endpoint (supports hash + query, zero API key!)
        val osResults = runCatching { queryOpenSubtitlesRest(cleanQ, langCode3, fileHash) }.getOrNull()
        if (!osResults.isNullOrEmpty()) {
            return@withContext Result.success(osResults)
        }

        // 2. Fallback: Podnapisi public JSON API
        val podResults = runCatching { queryPodnapisi(cleanQ, langCode3) }.getOrNull()
        if (!podResults.isNullOrEmpty()) {
            return@withContext Result.success(podResults)
        }

        Result.success(emptyList())
    }

    private fun queryOpenSubtitlesRest(
        query: String,
        langCode3: String,
        fileHash: String?
    ): List<OnlineSubtitleResult> {
        val encQ = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
        val endpoint = buildString {
            append("https://rest.opensubtitles.org/search")
            if (!fileHash.isNullOrBlank()) append("/moviehash-$fileHash")
            if (query.isNotBlank()) append("/query-$encQ")
            append("/sublanguageid-$langCode3")
        }
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
            connectTimeout = 8_000
            readTimeout = 10_000
        }
        try {
            if (conn.responseCode !in 200..299) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body)
            return buildList {
                for (i in 0 until minOf(arr.length(), 30)) {
                    val o = arr.optJSONObject(i) ?: continue
                    val dlUrl = o.optString("SubDownloadLink").takeIf { it.isNotBlank() } ?: continue
                    add(
                        OnlineSubtitleResult(
                            id = o.optString("IDSubtitleFile", i.toString()),
                            fileName = o.optString("SubFileName", o.optString("MovieReleaseName", "Subtitle")),
                            language = o.optString("LanguageName", langCode3.uppercase()),
                            format = o.optString("SubFormat", "srt").lowercase(),
                            downloads = o.optString("SubDownloadsCnt", "0").toIntOrNull() ?: 0,
                            rating = o.optString("SubRating", "0.0"),
                            downloadUrl = dlUrl,
                            source = "OpenSubtitles"
                        )
                    )
                }
            }.sortedByDescending { it.downloads }
        } finally {
            conn.disconnect()
        }
    }

    private fun queryPodnapisi(query: String, langCode3: String): List<OnlineSubtitleResult> {
        val lang2 = LanguageMatcher.canonicalize(langCode3) ?: "en"
        val encQ = URLEncoder.encode(query, "UTF-8")
        val endpoint = "https://www.podnapisi.net/subtitles/search/?keywords=$encQ&language=$lang2"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Mozilla/5.0 MXG/0.4")
            setRequestProperty("Accept", "application/json")
            connectTimeout = 8_000
            readTimeout = 10_000
        }
        try {
            if (conn.responseCode !in 200..299) return emptyList()
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            if (!body.trimStart().startsWith("{")) return emptyList()
            val data = JSONObject(body).optJSONArray("data") ?: return emptyList()
            return buildList {
                for (i in 0 until minOf(data.length(), 25)) {
                    val o = data.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val dl = "https://www.podnapisi.net/subtitles/$id/download"
                    val releases = o.optJSONArray("releases")
                    val relName = releases?.optString(0)?.takeIf { it.isNotBlank() }
                        ?: o.optJSONObject("movie")?.optString("title") ?: "Subtitle $id"
                    add(
                        OnlineSubtitleResult(
                            id = id,
                            fileName = relName,
                            language = lang2.uppercase(),
                            format = "srt",
                            downloads = o.optInt("stats_downloads", 0),
                            rating = o.optDouble("rating", 0.0).toString(),
                            downloadUrl = dl,
                            source = "Podnapisi"
                        )
                    )
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Downloads an online subtitle (auto-decompressing `.gz` from OpenSubtitles),
     * saves it into `cacheDir/mxg_online_subs/`, and returns `(fileName, format, textContent)`.
     */
    suspend fun downloadAndRead(
        context: Context,
        result: OnlineSubtitleResult
    ): Result<Triple<String, String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(result.downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
                connectTimeout = 10_000
                readTimeout = 15_000
            }
            val bytes = try {
                if (conn.responseCode !in 200..299) {
                    error("HTTP ${conn.responseCode}")
                }
                val isGz = result.downloadUrl.endsWith(".gz", ignoreCase = true) ||
                    conn.contentEncoding?.contains("gzip", ignoreCase = true) == true
                BufferedInputStream(conn.inputStream).use { input ->
                    if (isGz) {
                        GZIPInputStream(input).use { gz -> gz.readBytes() }
                    } else {
                        input.readBytes()
                    }
                }
            } finally {
                conn.disconnect()
            }

            // Decode UTF-8 / BOM / UTF-16 gracefully
            val text = when {
                bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
                    String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
                bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                    String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
                bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                    String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
                else -> String(bytes, Charsets.UTF_8)
            }

            val dir = File(context.cacheDir, "mxg_online_subs").apply { if (!exists()) mkdirs() }
            val safeName = result.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64)
            val ext = result.format.ifBlank { "srt" }
            val outFile = File(dir, "${safeName}.$ext")
            outFile.writeText(text)
            Triple(result.fileName, ext, text)
        }
    }
}
