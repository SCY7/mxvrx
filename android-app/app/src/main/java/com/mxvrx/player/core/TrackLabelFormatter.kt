package com.mxvrx.player.core

import java.util.Locale

/**
 * Formats audio and subtitle track labels so every track is distinctly named using
 * resolved language name, codec, channel layout, and optional unique title — preventing
 * the duplicate-name regression where containers share a generic `fmt.label`.
 */
object TrackLabelFormatter {

    data class RawTrackMeta(
        val label: String?,
        val language: String?,
        val mimeType: String?,
        val channelCount: Int = 0
    )

    fun resolveLanguageName(rawLang: String?): String? {
        if (rawLang.isNullOrBlank()) return null
        val cleaned = rawLang.trim().lowercase(Locale.ROOT).replace('_', '-')
        if (cleaned == "und" || cleaned == "unknown" || cleaned == "none" || cleaned == "zxx") return null
        return when (LanguageMatcher.canonicalize(cleaned)) {
            "en" -> "English"
            "hi" -> "Hindi"
            "ja" -> "Japanese"
            "es" -> "Spanish"
            "fr" -> "French"
            "de" -> "German"
            "ko" -> "Korean"
            "zh" -> "Chinese"
            "ta" -> "Tamil"
            "te" -> "Telugu"
            "ml" -> "Malayalam"
            "kn" -> "Kannada"
            "bn" -> "Bengali"
            "mr" -> "Marathi"
            "pa" -> "Punjabi"
            "pt" -> "Portuguese"
            "ru" -> "Russian"
            "ar" -> "Arabic"
            "it" -> "Italian"
            "tr" -> "Turkish"
            "id" -> "Indonesian"
            "th" -> "Thai"
            "vi" -> "Vietnamese"
            "pl" -> "Polish"
            "nl" -> "Dutch"
            else -> runCatching {
                val base = cleaned.substringBefore('-')
                val loc = Locale.forLanguageTag(base)
                loc.getDisplayLanguage(Locale.ENGLISH).takeIf { it.isNotBlank() && !it.equals(base, ignoreCase = true) }
            }.getOrNull() ?: cleaned.uppercase(Locale.ROOT)
        }
    }

    fun formatCodec(mimeType: String?): String {
        if (mimeType.isNullOrBlank()) return ""
        return when (mimeType.lowercase(Locale.ROOT)) {
            "audio/mp4a-latm", "audio/aac" -> "AAC"
            "audio/ac3" -> "AC3"
            "audio/eac3", "audio/eac3-joc" -> "E-AC3"
            "audio/vnd.dts" -> "DTS"
            "audio/vnd.dts.hd" -> "DTS-HD"
            "audio/vnd.dts.uhd" -> "DTS:X"
            "audio/true-hd" -> "TrueHD"
            "audio/opus" -> "Opus"
            "audio/vorbis" -> "Vorbis"
            "audio/flac" -> "FLAC"
            "audio/alac" -> "ALAC"
            "audio/mpeg", "audio/mp3" -> "MP3"
            "audio/raw", "audio/pcm" -> "PCM"
            "application/x-subrip" -> "SRT"
            "text/x-ssa", "text/x-ass" -> "ASS"
            "text/vtt" -> "VTT"
            "application/pgs" -> "PGS"
            "application/vobsub" -> "VOBSUB"
            else -> mimeType.substringAfter('/').uppercase(Locale.ROOT)
        }
    }

    fun formatChannels(channelCount: Int): String = when (channelCount) {
        1 -> "1.0"
        2 -> "2.0"
        3 -> "2.1"
        6 -> "5.1"
        8 -> "7.1"
        in 4..16 -> "${channelCount}ch"
        else -> ""
    }

    /**
     * Produces unique, human-readable names for a list of audio tracks.
     * Example: `"English — AAC 5.1"`, `"Hindi — AC3 5.1"`, `"Japanese — Opus 2.0 (Commentary)"`.
     */
    fun formatAudioLabels(tracks: List<RawTrackMeta>): List<String> {
        val raw = tracks.mapIndexed { idx, t ->
            val langName = resolveLanguageName(t.language)
            val codec = formatCodec(t.mimeType)
            val ch = formatChannels(t.channelCount)
            val spec = listOf(codec, ch).filter { it.isNotBlank() }.joinToString(" ")
            val cleanLabel = t.label?.trim()?.takeIf { it.isNotBlank() }

            // Avoid redundant/generic container labels duplicating language or shared across every track
            val base = buildString {
                if (langName != null) {
                    append(langName)
                    if (spec.isNotBlank()) append(" — $spec")
                } else if (cleanLabel != null) {
                    append(cleanLabel)
                    if (spec.isNotBlank() && !cleanLabel.contains(codec, ignoreCase = true)) {
                        append(" — $spec")
                    }
                } else {
                    append("Track ${idx + 1}")
                    if (spec.isNotBlank()) append(" — $spec")
                }
            }

            if (cleanLabel != null && langName != null &&
                !cleanLabel.equals(langName, ignoreCase = true) &&
                !cleanLabel.equals(t.language, ignoreCase = true) &&
                !cleanLabel.equals("audio", ignoreCase = true) &&
                !cleanLabel.equals("und", ignoreCase = true)
            ) {
                "$base ($cleanLabel)"
            } else {
                base
            }
        }
        return deduplicateLabels(raw)
    }

    fun formatSubtitleLabels(tracks: List<RawTrackMeta>): List<String> {
        val raw = tracks.mapIndexed { idx, t ->
            val langName = resolveLanguageName(t.language)
            val codec = formatCodec(t.mimeType)
            val cleanLabel = t.label?.trim()?.takeIf { it.isNotBlank() }
            val base = when {
                langName != null && cleanLabel != null &&
                    !cleanLabel.equals(langName, ignoreCase = true) &&
                    !cleanLabel.equals(t.language, ignoreCase = true) -> "$langName ($cleanLabel)"
                langName != null -> langName
                cleanLabel != null -> cleanLabel
                else -> "Subtitle ${idx + 1}"
            }
            if (codec.isNotBlank() && !base.contains(codec, ignoreCase = true)) "$base [$codec]" else base
        }
        return deduplicateLabels(raw)
    }

    private fun deduplicateLabels(labels: List<String>): List<String> {
        val counts = labels.groupingBy { it }.eachCount()
        val seen = mutableMapOf<String, Int>()
        return labels.map { lbl ->
            if ((counts[lbl] ?: 0) > 1) {
                val n = (seen[lbl] ?: 0) + 1
                seen[lbl] = n
                "$lbl #$n"
            } else {
                lbl
            }
        }
    }
}
