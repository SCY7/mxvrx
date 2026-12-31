package com.mxvrx.player.core

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.File
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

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

data class ParsedMediaQuery(
    val title: String,
    val season: Int? = null,
    val episode: Int? = null
) {
    val isSeries: Boolean get() = season != null && episode != null
    val displayQuery: String
        get() = if (isSeries) {
            "$title S${season.toString().padStart(2, '0')}E${episode.toString().padStart(2, '0')}"
        } else title
}

/**
 * Keyless online subtitle search & direct download pipeline (ZERO API key or sign-up needed):
 *
 * 1. **Primary (OpenSubtitles v3 Public Endpoint):**
 *    - Resolves cleaned title → IMDb ID via IMDb's public suggestion JSON
 *      (`https://v3.sg.media-imdb.com/suggestion/x/<encoded_query>.json`).
 *    - Fetches direct `.srt` links from `https://opensubtitles-v3.strem.io/subtitles/movie/<id>.json`
 *      or `.../series/<id>:<season>:<episode>.json`.
 * 2. **Secondary Fallback (Podnapisi XML):**
 *    - Queries `https://www.podnapisi.net/subtitles/search/old?sXML=1&sK=<query>`.
 *    - Extracts `.srt`/`.ass`/`.vtt` directly from returned `.zip` archive on download.
 */
object OnlineSubtitleClient {

    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) MXG/0.5"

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

    /**
     * Parses a video filename into a clean title while preserving `SxxExx` episode info if present.
     */
    fun parseMediaQuery(fileName: String): ParsedMediaQuery {
        val base = fileName
            .substringBeforeLast('.')
            .replace(Regex("\\[.*?\\]|\\(.*?\\)"), " ")
            .replace(Regex("[._]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        // Match S01E02 / s1e2 / 1x02
        val epRegex = Regex("\\bS(\\d{1,2})\\s*E(\\d{1,3})\\b|\\b(\\d{1,2})x(\\d{2,3})\\b", RegexOption.IGNORE_CASE)
        val epMatch = epRegex.find(base)
        val season = epMatch?.let { (it.groupValues[1].ifBlank { it.groupValues[3] }).toIntOrNull() }
        val episode = epMatch?.let { (it.groupValues[2].ifBlank { it.groupValues[4] }).toIntOrNull() }

        val beforeEpisode = if (epMatch != null && epMatch.range.first > 0) {
            base.substring(0, epMatch.range.first)
        } else {
            base
        }

        val cut = Regex(
            "\\s+(?:(?:19|20)\\d{2}\\b|\\b(?:2160p|1080p|720p|480p|4k|uhd|hdr10?|dovi|dv|sdr|web[- ]?dl|webrip|bluray|bdrip|brrip|hdrip|remux|x264|x265|hevc|h264|h265|10bit|aac|ac3|eac3|dts|truehd|atmos|ddp5\\.?1?|ddp|extended|proper|repack)\\b).*",
            RegexOption.IGNORE_CASE
        ).replace(beforeEpisode, "")

        val cleanedTitle = cut
            .replace(Regex("-[A-Za-z0-9]+$"), "")
            .replace(Regex("-+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { beforeEpisode.trim() }
            .ifBlank { base }

        return ParsedMediaQuery(title = cleanedTitle, season = season, episode = episode)
    }

    fun cleanSearchQuery(fileName: String): String = parseMediaQuery(fileName).displayQuery

    suspend fun search(
        query: String,
        langCode3: String,
        @Suppress("UNUSED_PARAMETER") fileHash: String? = null
    ): Result<List<OnlineSubtitleResult>> = withContext(Dispatchers.IO) {
        val parsed = parseMediaQuery(query)
        if (parsed.title.isBlank()) return@withContext Result.success(emptyList())

        var networkFailure: Throwable? = null

        // 1. Primary Keyless: IMDb suggestion -> OpenSubtitles v3 public endpoint
        try {
            val imdbId = lookupImdbId(parsed.title, parsed.isSeries)
            if (imdbId != null) {
                val osResults = queryOpenSubtitlesV3(imdbId, parsed, langCode3)
                if (osResults.isNotEmpty()) {
                    return@withContext Result.success(osResults)
                }
            }
        } catch (t: Throwable) {
            if (isOfflineError(t)) networkFailure = t
        }

        // 2. Secondary Keyless Fallback: Podnapisi public XML search
        try {
            val podResults = queryPodnapisiXml(parsed.displayQuery, langCode3)
            if (podResults.isNotEmpty()) {
                return@withContext Result.success(podResults)
            }
        } catch (t: Throwable) {
            if (isOfflineError(t)) networkFailure = t
        }

        if (networkFailure != null) {
            Result.failure(Exception("Offline or unreachable — check your internet connection"))
        } else {
            Result.success(emptyList())
        }
    }

    private fun isOfflineError(t: Throwable): Boolean =
        t is UnknownHostException || t is ConnectException || t is SocketTimeoutException

    internal fun lookupImdbId(title: String, preferSeries: Boolean): String? {
        val enc = URLEncoder.encode(title.lowercase(), "UTF-8").replace("+", "%20")
        val endpoint = "https://v3.sg.media-imdb.com/suggestion/x/$enc.json"
        val body = httpGetText(endpoint, accept = "application/json") ?: return null
        return parseImdbSuggestionId(body, preferSeries)
    }

    internal fun parseImdbSuggestionId(jsonBody: String, preferSeries: Boolean): String? = runCatching {
        val arr = JSONObject(jsonBody).optJSONArray("d") ?: return null
        var fallbackId: String? = null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (!id.startsWith("tt")) continue
            val qid = o.optString("qid").lowercase()
            if (fallbackId == null) fallbackId = id
            val isTv = qid.contains("tv") || qid.contains("series") || qid.contains("mini")
            val isMovie = qid.contains("movie") || qid.contains("feature") || qid.contains("short")
            if (preferSeries && isTv) return id
            if (!preferSeries && isMovie) return id
        }
        fallbackId
    }.getOrNull()

    private fun queryOpenSubtitlesV3(
        imdbId: String,
        parsed: ParsedMediaQuery,
        langCode3: String
    ): List<OnlineSubtitleResult> {
        val path = if (parsed.isSeries) {
            "series/$imdbId:${parsed.season}:${parsed.episode}.json"
        } else {
            "movie/$imdbId.json"
        }
        val endpoint = "https://opensubtitles-v3.strem.io/subtitles/$path"
        val body = httpGetText(endpoint, accept = "application/json") ?: return emptyList()
        return parseOpenSubtitlesV3Json(body, parsed.displayQuery, langCode3)
    }

    internal fun parseOpenSubtitlesV3Json(
        jsonBody: String,
        titleHint: String,
        langCode3: String
    ): List<OnlineSubtitleResult> = runCatching {
        val subs = JSONObject(jsonBody).optJSONArray("subtitles") ?: return emptyList()
        val wantedCanon = LanguageMatcher.canonicalize(langCode3)
        val matched = mutableListOf<OnlineSubtitleResult>()
        val others = mutableListOf<OnlineSubtitleResult>()

        for (i in 0 until subs.length()) {
            val o = subs.optJSONObject(i) ?: continue
            val url = o.optString("url").takeIf { it.startsWith("http") } ?: continue
            val langRaw = o.optString("lang", "eng")
            val langCanon = LanguageMatcher.canonicalize(langRaw)
            val id = o.optString("id", "$i")
            val langLabel = TrackLabelFormatter.resolveLanguageName(langRaw) ?: langRaw.uppercase()
            val fmt = if (url.contains(".ass", true)) "ass" else if (url.contains(".vtt", true)) "vtt" else "srt"
            val item = OnlineSubtitleResult(
                id = "osv3_$id",
                fileName = "$titleHint • $langLabel #$id.$fmt",
                language = langLabel,
                format = fmt,
                downloads = 0,
                rating = "v3",
                downloadUrl = url,
                source = "OpenSubtitles v3"
            )
            if (wantedCanon == null || langCanon == wantedCanon) {
                matched.add(item)
            } else {
                others.add(item)
            }
        }
        (if (matched.isNotEmpty()) matched else others).take(30)
    }.getOrDefault(emptyList())

    private fun queryPodnapisiXml(query: String, langCode3: String): List<OnlineSubtitleResult> {
        val lang2 = LanguageMatcher.canonicalize(langCode3) ?: "en"
        val encQ = URLEncoder.encode(query, "UTF-8")
        val endpoint = "https://www.podnapisi.net/subtitles/search/old?sXML=1&sK=$encQ&sL=$lang2"
        val body = httpGetText(endpoint, accept = "application/xml,text/xml") ?: return emptyList()
        return parsePodnapisiXml(body, lang2)
    }

    internal fun parsePodnapisiXml(xml: String, fallbackLang: String): List<OnlineSubtitleResult> {
        val blockRegex = Regex("<subtitle>(.*?)</subtitle>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        fun tag(block: String, name: String): String =
            Regex("<$name>(.*?)</$name>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(block)?.groupValues?.get(1)
                ?.replace("<![CDATA[", "")?.replace("]]>", "")
                ?.replace("&amp;", "&")?.replace("&lt;", "<")?.replace("&gt;", ">")
                ?.trim().orEmpty()

        return blockRegex.findAll(xml).take(25).mapNotNull { m ->
            val b = m.groupValues[1]
            val pid = tag(b, "pid").ifBlank { tag(b, "id") }
            if (pid.isBlank()) return@mapNotNull null
            val release = tag(b, "release").ifBlank { tag(b, "title") }.ifBlank { "Subtitle $pid" }
            val langRaw = tag(b, "languageName").ifBlank { tag(b, "language") }.ifBlank { fallbackLang.uppercase() }
            val downloads = tag(b, "downloads").toIntOrNull() ?: 0
            val rating = tag(b, "rating").ifBlank { "0.0" }
            val dlUrl = tag(b, "url").takeIf { it.startsWith("http") }
                ?.let { if (it.endsWith("/download")) it else "${it.trimEnd('/')}/download" }
                ?: "https://www.podnapisi.net/subtitles/$pid/download"
            OnlineSubtitleResult(
                id = "pod_$pid",
                fileName = release,
                language = langRaw,
                format = "srt",
                downloads = downloads,
                rating = rating,
                downloadUrl = dlUrl,
                source = "Podnapisi"
            )
        }.toList().sortedByDescending { it.downloads }
    }

    private fun httpGetText(endpoint: String, accept: String): String? {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", accept)
            connectTimeout = 8_000
            readTimeout = 10_000
        }
        return try {
            if (conn.responseCode !in 200..299) null
            else conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Downloads an online subtitle (handles plain `.srt`, `.gz`, and Podnapisi `.zip` archives),
     * decodes UTF-8/BOM/UTF-16 cleanly, caches in `cacheDir/mxg_online_subs/`, and returns
     * `(fileName, format, textContent)`.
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
            val rawBytes = try {
                if (conn.responseCode !in 200..299) {
                    error("HTTP ${conn.responseCode}")
                }
                val isGz = result.downloadUrl.endsWith(".gz", ignoreCase = true) ||
                    conn.contentEncoding?.contains("gzip", ignoreCase = true) == true
                BufferedInputStream(conn.inputStream).use { input ->
                    if (isGz) GZIPInputStream(input).use { it.readBytes() }
                    else input.readBytes()
                }
            } finally {
                conn.disconnect()
            }

            val (resolvedName, resolvedExt, subBytes) = extractSubtitleBytes(rawBytes, result.fileName, result.format)
            val text = decodeTextBytes(subBytes)
            val dir = File(context.cacheDir, "mxg_online_subs").apply { if (!exists()) mkdirs() }
            val safeName = resolvedName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64)
            val outFile = File(dir, "$safeName.$resolvedExt")
            outFile.writeText(text, Charsets.UTF_8)
            Triple(resolvedName, resolvedExt, text)
        }
    }

    /**
     * Detects ZIP magic header (`PK\x03\x04`) and extracts the first `.srt`/`.ass`/`.ssa`/`.vtt` file.
     */
    internal fun extractSubtitleBytes(
        rawBytes: ByteArray,
        fallbackName: String,
        fallbackExt: String
    ): Triple<String, String, ByteArray> {
        val isZip = rawBytes.size >= 4 &&
            rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte() &&
            rawBytes[2] == 0x03.toByte() && rawBytes[3] == 0x04.toByte()
        if (!isZip) {
            return Triple(fallbackName, fallbackExt.ifBlank { "srt" }, rawBytes)
        }
        ZipInputStream(ByteArrayInputStream(rawBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.substringAfterLast('/')
                    val ext = name.substringAfterLast('.', "").lowercase()
                    if (ext in setOf("srt", "ass", "ssa", "vtt")) {
                        val content = zis.readBytes()
                        if (content.isNotEmpty()) {
                            return Triple(name, ext, content)
                        }
                    }
                }
                entry = zis.nextEntry
            }
        }
        error("No .srt/.ass/.vtt file found inside subtitle archive")
    }

    private fun decodeTextBytes(bytes: ByteArray): String = when {
        bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte() ->
            String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
            String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
            String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> String(bytes, Charsets.UTF_8)
    }

    /** Unused legacy stub preserved for source compatibility if referenced. */
    fun computeOsdbHash(@Suppress("UNUSED_PARAMETER") filePath: String): String? = null
}
