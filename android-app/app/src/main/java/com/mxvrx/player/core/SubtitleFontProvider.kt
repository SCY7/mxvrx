package com.mxvrx.player.core

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import java.io.File
import java.io.FileOutputStream

/**
 * Resolves built-in and user-imported `.ttf`/`.otf` fonts cleanly for both
 * embedded Media3 `SubtitleView` (Android `Typeface`) and Compose external dual subtitles.
 */
object SubtitleFontProvider {

    fun importFontFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            val dir = File(context.filesDir, "custom_fonts").apply { if (!exists()) mkdirs() }
            val ext = uri.lastPathSegment?.substringAfterLast('.', "ttf")
                ?.lowercase()?.takeIf { it == "ttf" || it == "otf" } ?: "ttf"
            val dest = File(dir, "subtitle_custom_${System.currentTimeMillis()}.$ext")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { out -> input.copyTo(out) }
            } ?: return null
            // Validate font parses safely
            Typeface.createFromFile(dest)
            dest.absolutePath
        }.getOrNull()
    }

    fun resolveTypeface(style: SubtitleFontStyle, customPath: String): Typeface {
        return when (style) {
            SubtitleFontStyle.CUSTOM -> {
                if (customPath.isNotBlank() && File(customPath).exists()) {
                    runCatching { Typeface.createFromFile(customPath) }.getOrDefault(Typeface.DEFAULT)
                } else Typeface.DEFAULT
            }
            SubtitleFontStyle.MEDIUM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            SubtitleFontStyle.BOLD -> Typeface.DEFAULT_BOLD
            SubtitleFontStyle.CONDENSED -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
            SubtitleFontStyle.ROUNDED -> Typeface.create("sans-serif-rounded", Typeface.NORMAL)
            SubtitleFontStyle.SERIF -> Typeface.SERIF
            SubtitleFontStyle.MONOSPACE -> Typeface.MONOSPACE
            SubtitleFontStyle.CASUAL -> Typeface.create("casual", Typeface.NORMAL)
            SubtitleFontStyle.DEFAULT -> Typeface.SANS_SERIF
        }
    }

    fun resolveComposeFont(style: SubtitleFontStyle, customPath: String): Pair<FontFamily, FontWeight> {
        val weight = when (style) {
            SubtitleFontStyle.BOLD -> FontWeight.Bold
            SubtitleFontStyle.MEDIUM -> FontWeight.Medium
            else -> FontWeight.Normal
        }
        val family = when (style) {
            SubtitleFontStyle.SERIF -> FontFamily.Serif
            SubtitleFontStyle.MONOSPACE -> FontFamily.Monospace
            SubtitleFontStyle.CASUAL -> FontFamily.Cursive
            SubtitleFontStyle.CUSTOM,
            SubtitleFontStyle.CONDENSED,
            SubtitleFontStyle.ROUNDED,
            SubtitleFontStyle.MEDIUM -> FontFamily(resolveTypeface(style, customPath))
            else -> FontFamily.SansSerif
        }
        return family to weight
    }
}
