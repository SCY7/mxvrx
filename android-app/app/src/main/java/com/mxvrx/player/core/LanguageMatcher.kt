package com.mxvrx.player.core

import java.util.Locale

/**
 * Deterministic ISO-639-1 / ISO-639-2 / display-name language matcher so preferred
 * audio and subtitle languages (e.g. `en` matching `eng`, `en-US`, `English`) always
 * resolve accurately across MKV, MP4, and HLS containers.
 */
object LanguageMatcher {

    private val groups: List<Set<String>> = listOf(
        setOf("en", "eng", "english", "en-us", "en-gb", "en-in", "en-au"),
        setOf("hi", "hin", "hindi", "hi-in"),
        setOf("ja", "jpn", "jap", "japanese", "ja-jp"),
        setOf("es", "spa", "spanish", "espanol", "español", "es-es", "es-419", "es-mx"),
        setOf("fr", "fra", "fre", "french", "francais", "français", "fr-fr"),
        setOf("de", "deu", "ger", "german", "deutsch", "de-de"),
        setOf("ko", "kor", "korean", "ko-kr"),
        setOf("zh", "zho", "chi", "chinese", "mandarin", "cantonese", "zh-cn", "zh-tw", "zh-hans", "zh-hant"),
        setOf("ta", "tam", "tamil", "ta-in"),
        setOf("te", "tel", "telugu", "te-in"),
        setOf("ml", "mal", "malayalam", "ml-in"),
        setOf("kn", "kan", "kannada", "kn-in"),
        setOf("bn", "ben", "bengali", "bangla", "bn-in"),
        setOf("mr", "mar", "marathi", "mr-in"),
        setOf("pa", "pan", "punjabi", "pa-in"),
        setOf("pt", "por", "portuguese", "pt-br", "pt-pt"),
        setOf("ru", "rus", "russian", "ru-ru"),
        setOf("ar", "ara", "arabic", "ar-sa"),
        setOf("it", "ita", "italian", "it-it"),
        setOf("tr", "tur", "turkish", "tr-tr"),
        setOf("id", "ind", "indonesian", "id-id"),
        setOf("th", "tha", "thai", "th-th"),
        setOf("vi", "vie", "vietnamese", "vi-vn"),
        setOf("pl", "pol", "polish", "pl-pl"),
        setOf("nl", "nld", "dut", "dutch", "nl-nl")
    )

    private val aliasToCanonical: Map<String, String> = buildMap {
        groups.forEach { g ->
            val canonical = g.first()
            g.forEach { put(it, canonical) }
        }
    }

    fun canonicalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().lowercase(Locale.ROOT).replace('_', '-')
        if (cleaned == "und" || cleaned == "unknown" || cleaned == "none") return null
        aliasToCanonical[cleaned]?.let { return it }
        val base = cleaned.substringBefore('-').substringBefore(' ').trim()
        aliasToCanonical[base]?.let { return it }
        // Try matching a full language token inside a label like "English [AC3 5.1]"
        val tokens = cleaned.split(Regex("[^a-z]+")).filter { it.length >= 2 }
        for (tok in tokens) {
            aliasToCanonical[tok]?.let { return it }
        }
        return base.takeIf { it.length in 2..3 }
    }

    fun matches(preferred: String?, languageTag: String?, label: String? = null): Boolean {
        val pref = canonicalize(preferred) ?: return false
        val langCanon = canonicalize(languageTag)
        if (langCanon == pref) return true
        val labelCanon = canonicalize(label)
        if (labelCanon == pref) return true
        // Also check word boundary inside label if container left language = "und"
        if (!label.isNullOrBlank()) {
            val lower = label.lowercase(Locale.ROOT)
            val group = groups.firstOrNull { it.first() == pref }
            if (group != null) {
                for (alias in group) {
                    if (alias.length >= 3 && Regex("\\b${Regex.escape(alias)}\\b").containsMatchIn(lower)) {
                        return true
                    }
                }
            }
        }
        return false
    }

    /**
     * Picks the best track index matching `preferredLang`.
     * Returns -1 if no track matches. Avoids commentary/descriptive tracks when a main track exists.
     */
    fun findBestTrackIndex(
        preferredLang: String?,
        tracks: List<Pair<String?, String?>>
    ): Int {
        if (preferredLang.isNullOrBlank() || tracks.isEmpty()) return -1
        var bestIdx = -1
        var bestScore = Int.MIN_VALUE
        tracks.forEachIndexed { idx, (lang, label) ->
            if (!matches(preferredLang, lang, label)) return@forEachIndexed
            val lowerLabel = (label ?: "").lowercase(Locale.ROOT)
            var score = 100
            if (canonicalize(lang) == canonicalize(preferredLang)) score += 30
            if (lowerLabel.contains("commentary") || lowerLabel.contains("descriptive") || lowerLabel.contains("forced")) {
                score -= 40
            }
            if (lowerLabel.contains("original") || lowerLabel.contains("main") || lowerLabel.contains("5.1") || lowerLabel.contains("atmos")) {
                score += 10
            }
            if (score > bestScore) {
                bestScore = score
                bestIdx = idx
            }
        }
        return bestIdx
    }
}
