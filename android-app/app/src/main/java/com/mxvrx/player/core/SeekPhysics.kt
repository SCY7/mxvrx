package com.mxvrx.player.core

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sign

/**
 * Pure Kotlin math utilities for MX-Player-feel physical-cm seek acceleration
 * and baked-in letterbox/pillarbox black-bar detection for Ambient Mode.
 */
object SeekPhysics {

    /**
     * Converts pixel drag distance to physical centimeters using `xdpi`
     * (falling back to density-scaled dp when xdpi is missing/invalid).
     */
    fun pixelsToCm(dxPx: Float, xdpi: Float, density: Float): Float {
        val effectiveDpi = if (xdpi.isFinite() && xdpi in 72f..900f) xdpi else (density * 160f)
        return dxPx / (effectiveDpi / 2.54f)
    }

    /**
     * Progressive non-linear MX-style seek curve:
     *   deltaSeconds = sign(dxCm) * (baseRate * |dxCm| + accelFactor * |dxCm|^1.8) * sensitivity
     * Small nudges (~0.5–1.5 cm) give fine 1–8s control; longer drags accelerate smoothly across minutes.
     */
    fun computeSeekDeltaMs(
        dxCmFromStart: Float,
        sensitivity: Float,
        baseRateSecPerCm: Float = 2.6f,
        accelFactor: Float = 1.35f
    ): Long {
        val mag = abs(dxCmFromStart)
        if (mag < 0.04f) return 0L
        val curvedSec = (baseRateSecPerCm * mag) + (accelFactor * mag.toDouble().pow(1.8).toFloat())
        val scaledSec = sign(dxCmFromStart) * curvedSec * sensitivity.coerceIn(0.15f, 3.0f)
        return (scaledSec * 1000f).toLong()
    }

    /**
     * Computes adaptive preview extraction interval (1s, 2s, or 3s) based on video duration.
     */
    fun adaptivePreviewIntervalMs(durationMs: Long): Long = when {
        durationMs < 20L * 60_000L -> 1_000L   // < 20 min: 1 frame/sec
        durationMs < 90L * 60_000L -> 2_000L   // 20–90 min: 1 frame/2s
        else -> 3_000L                          // 90+ min: 1 frame/3s
    }

    /**
     * Detects continuous near-black baked-in letterbox/pillarbox bars in a low-res RGB bitmap.
     * Returns normalized crop fractions (left, top, right, bottom) in `0f..1f`.
     */
    data class ActivePictureFractions(
        val left: Float = 0f,
        val top: Float = 0f,
        val right: Float = 1f,
        val bottom: Float = 1f
    ) {
        val hasTopOrBottomBars: Boolean get() = top > 0.04f || bottom < 0.96f
        val hasSideBars: Boolean get() = left > 0.04f || right < 0.96f
        val hasAnyBars: Boolean get() = hasTopOrBottomBars || hasSideBars

        fun toRect(width: Int, height: Int): Rect = Rect(
            (left * width).toInt().coerceIn(0, (width - 2).coerceAtLeast(0)),
            (top * height).toInt().coerceIn(0, (height - 2).coerceAtLeast(0)),
            (right * width).toInt().coerceIn(2, width.coerceAtLeast(2)),
            (bottom * height).toInt().coerceIn(2, height.coerceAtLeast(2))
        )
    }

    fun detectActivePictureBounds(
        pixels: IntArray,
        width: Int,
        height: Int,
        lumaThreshold: Int = 20
    ): ActivePictureFractions {
        if (width < 8 || height < 8 || pixels.size < width * height) {
            return ActivePictureFractions()
        }

        fun rowIsBlack(y: Int): Boolean {
            val rowOff = y * width
            var brightCount = 0
            val allowedBright = (width * 0.04f).toInt().coerceAtLeast(1)
            for (x in 0 until width) {
                val p = pixels[rowOff + x]
                val r = (p ushr 16) and 0xFF
                val g = (p ushr 8) and 0xFF
                val b = p and 0xFF
                val luma = (2126 * r + 7152 * g + 722 * b) / 10_000
                if (luma > lumaThreshold) {
                    brightCount++
                    if (brightCount > allowedBright) return false
                }
            }
            return true
        }

        fun colIsBlack(x: Int): Boolean {
            var brightCount = 0
            val allowedBright = (height * 0.04f).toInt().coerceAtLeast(1)
            for (y in 0 until height) {
                val p = pixels[y * width + x]
                val r = (p ushr 16) and 0xFF
                val g = (p ushr 8) and 0xFF
                val b = p and 0xFF
                val luma = (2126 * r + 7152 * g + 722 * b) / 10_000
                if (luma > lumaThreshold) {
                    brightCount++
                    if (brightCount > allowedBright) return false
                }
            }
            return true
        }

        val maxRowCrop = (height * 0.28f).toInt()
        val maxColCrop = (width * 0.28f).toInt()

        var topRow = 0
        while (topRow < maxRowCrop && rowIsBlack(topRow)) topRow++

        var botRow = height - 1
        while (botRow > height - 1 - maxRowCrop && rowIsBlack(botRow)) botRow--

        var leftCol = 0
        while (leftCol < maxColCrop && colIsBlack(leftCol)) leftCol++

        var rightCol = width - 1
        while (rightCol > width - 1 - maxColCrop && colIsBlack(rightCol)) rightCol--

        // If the entire frame is black/dark, don't crop aggressively
        if (botRow - topRow < height / 3 || rightCol - leftCol < width / 3) {
            return ActivePictureFractions()
        }

        return ActivePictureFractions(
            left = leftCol.toFloat() / width,
            top = topRow.toFloat() / height,
            right = (rightCol + 1).toFloat() / width,
            bottom = (botRow + 1).toFloat() / height
        )
    }

    fun detectActivePictureBounds(bitmap: Bitmap): ActivePictureFractions {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        return detectActivePictureBounds(px, w, h)
    }

    fun colorLuma(argb: Int): Float {
        val r = Color.red(argb) / 255f
        val g = Color.green(argb) / 255f
        val b = Color.blue(argb) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    /**
     * Exponential moving average (EMA) smoother for Ambient Mode luminance so rapid scene
     * cuts or bright highlights never cause distracting flickering/strobing.
     */
    class AmbientLuminanceSmoother(private val alpha: Float = 0.22f) {
        private var smoothed: Float = -1f

        fun update(rawLuminance: Float): Float {
            val clamped = rawLuminance.coerceIn(0f, 1f)
            smoothed = if (smoothed < 0f) clamped else smoothed + alpha * (clamped - smoothed)
            return smoothed
        }

        fun reset() {
            smoothed = -1f
        }
    }

    /**
     * Hysteresis/debouncer for baked-in black-bar crop bounds: requires [confirmFrames]
     * consecutive readings differing beyond [deadband] before switching the active crop,
     * eliminating jumping bars during dark scenes.
     */
    class CropHysteresis(
        private val deadband: Float = 0.03f,
        private val confirmFrames: Int = 5
    ) {
        private var stable = ActivePictureFractions()
        private var pending = ActivePictureFractions()
        private var pendingCount = 0

        fun update(candidate: ActivePictureFractions): ActivePictureFractions {
            val differsFromStable =
                abs(candidate.left - stable.left) > deadband ||
                    abs(candidate.top - stable.top) > deadband ||
                    abs(candidate.right - stable.right) > deadband ||
                    abs(candidate.bottom - stable.bottom) > deadband

            if (!differsFromStable) {
                pendingCount = 0
                pending = stable
                return stable
            }

            val matchesPending =
                abs(candidate.left - pending.left) <= deadband &&
                    abs(candidate.top - pending.top) <= deadband &&
                    abs(candidate.right - pending.right) <= deadband &&
                    abs(candidate.bottom - pending.bottom) <= deadband

            if (matchesPending) {
                pendingCount++
            } else {
                pending = candidate
                pendingCount = 1
            }

            if (pendingCount >= confirmFrames) {
                stable = candidate
                pendingCount = 0
            }
            return stable
        }

        fun reset() {
            stable = ActivePictureFractions()
            pending = ActivePictureFractions()
            pendingCount = 0
        }
    }
}
