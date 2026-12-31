package com.mxvrx.player.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Cohesive Liquid Glass 2.0 design tokens & modifiers for MXG:
 * frosted translucent dark-tinted capsules with crisp 1dp top-lit specular hairline borders
 * and soft luminous active-toggle highlights.
 */
object LiquidGlass {

    @Composable
    fun ambientBackdropBrush(): Brush {
        val cs = MaterialTheme.colorScheme
        val isDark = cs.background.luminance() < 0.4f
        return if (isDark) {
            Brush.verticalGradient(
                0f to cs.primary.copy(alpha = 0.14f),
                0.30f to cs.background,
                0.70f to cs.surfaceContainerLowest,
                1f to cs.tertiary.copy(alpha = 0.10f)
            )
        } else {
            Brush.verticalGradient(
                0f to cs.primary.copy(alpha = 0.12f),
                0.45f to cs.background,
                1f to cs.secondary.copy(alpha = 0.10f)
            )
        }
    }

    @Composable
    fun surfaceFillBrush(
        emphasized: Boolean = false,
        opacityOverride: Float? = null
    ): Brush {
        val cs = MaterialTheme.colorScheme
        val isDark = cs.background.luminance() < 0.4f
        val topAlpha = opacityOverride ?: if (isDark) {
            if (emphasized) 0.24f else 0.14f
        } else {
            if (emphasized) 0.88f else 0.74f
        }
        val bottomAlpha = opacityOverride?.times(0.8f) ?: if (isDark) {
            if (emphasized) 0.12f else 0.07f
        } else {
            if (emphasized) 0.72f else 0.58f
        }
        val baseTop = if (isDark) {
            if (emphasized) cs.primary else Color.White
        } else {
            if (emphasized) cs.primaryContainer else Color.White
        }
        val baseBottom = cs.surfaceVariant
        return Brush.verticalGradient(
            listOf(
                baseTop.copy(alpha = topAlpha),
                baseBottom.copy(alpha = bottomAlpha)
            )
        )
    }

    @Composable
    fun specularBorderBrush(emphasized: Boolean = false): Brush {
        val cs = MaterialTheme.colorScheme
        val isDark = cs.background.luminance() < 0.4f
        return if (isDark) {
            Brush.verticalGradient(
                listOf(
                    if (emphasized) cs.primary.copy(alpha = 0.70f) else Color.White.copy(alpha = 0.32f),
                    Color.White.copy(alpha = 0.09f),
                    if (emphasized) cs.tertiary.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.14f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    if (emphasized) cs.primary.copy(alpha = 0.52f) else Color.White.copy(alpha = 0.92f),
                    cs.outline.copy(alpha = 0.18f)
                )
            )
        }
    }
}

@Composable
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(20.dp),
    emphasized: Boolean = false,
    borderWidth: Dp = 1.dp,
    opacityOverride: Float? = null
): Modifier = this
    .clip(shape)
    .background(LiquidGlass.surfaceFillBrush(emphasized = emphasized, opacityOverride = opacityOverride), shape)
    .border(borderWidth, LiquidGlass.specularBorderBrush(emphasized = emphasized), shape)

/**
 * Split-capsule Liquid Glass 2.0 container for the MXG playback UI.
 * Bright top-edge specular hairline + rich frosted dark-tinted fill for razor-sharp readability
 * over both bright sky frames and dark cinema scenes.
 */
@Composable
fun Modifier.liquidGlassCapsule(
    opacity: Float = 0.62f,
    shape: Shape = RoundedCornerShape(999.dp)
): Modifier {
    val a = opacity.coerceIn(0f, 1f)
    val fill = Brush.verticalGradient(
        listOf(
            Color(0xFF282B36).copy(alpha = (a * 0.78f).coerceIn(0f, 0.92f)),
            Color(0xFF141720).copy(alpha = (a * 0.88f).coerceIn(0f, 0.96f))
        )
    )
    val specular = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = (0.14f + a * 0.34f).coerceIn(0.10f, 0.48f)),
        0.35f to Color.White.copy(alpha = (0.06f + a * 0.10f).coerceIn(0.05f, 0.18f)),
        1.0f to Color.White.copy(alpha = (0.09f + a * 0.14f).coerceIn(0.06f, 0.24f))
    )
    return this
        .clip(shape)
        .background(fill, shape)
        .border(1.dp, specular, shape)
}

/**
 * Subtle luminous glass highlight for active dock toggles (Ambient ON, Repeat ON, BG Play, Play ring).
 */
@Composable
fun Modifier.liquidGlassActiveChip(
    active: Boolean,
    accent: Color = Color.White,
    shape: Shape = RoundedCornerShape(999.dp)
): Modifier = if (!active) this else this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                accent.copy(alpha = 0.24f),
                accent.copy(alpha = 0.10f)
            )
        ),
        shape
    )
    .border(0.9.dp, accent.copy(alpha = 0.48f), shape)

@Composable
fun Modifier.liquidGlassOverlayPill(
    opacity: Float,
    shape: Shape = RoundedCornerShape(999.dp)
): Modifier = liquidGlassCapsule(opacity = opacity, shape = shape)
