package com.mxvrx.player.ui.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.mxvrx.player.core.SeekbarStyle
import com.mxvrx.player.core.VideoChapter
import kotlin.math.PI
import kotlin.math.sin

/**
 * Liquid Glass 2.0 seekbar supporting Classic/Flat (crisp white vertical-pill thumb),
 * Pill, and animated Wave/Squiggly styles, plus subtle chapter ticks & A-B loop dots.
 */
@Composable
fun MxgSeekbar(
    valueMs: Long,
    durationMs: Long,
    style: SeekbarStyle,
    isPlaying: Boolean,
    chapters: List<VideoChapter> = emptyList(),
    abStartMs: Long? = null,
    abEndMs: Long? = null,
    activeColor: Color = Color.White,
    inactiveColor: Color = Color.White.copy(alpha = 0.28f),
    modifier: Modifier = Modifier,
    onSeekStart: () -> Unit,
    onSeekChange: (Long) -> Unit,
    onSeekFinish: (Long) -> Unit
) {
    val safeDur = durationMs.coerceAtLeast(1L)
    val fraction = (valueMs.toFloat() / safeDur).coerceIn(0f, 1f)
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableFloatStateOf(0f) }

    val transition = rememberInfiniteTransition(label = "waveSeek")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    val touchModifier = Modifier
        .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
        .pointerInput(safeDur) {
            detectTapGestures { offset ->
                val f = (offset.x / widthPx).coerceIn(0f, 1f)
                val target = (f * safeDur).toLong()
                onSeekStart()
                onSeekChange(target)
                onSeekFinish(target)
            }
        }
        .pointerInput(safeDur) {
            detectHorizontalDragGestures(
                onDragStart = { offset ->
                    dragging = 1f
                    onSeekStart()
                    val f = (offset.x / widthPx).coerceIn(0f, 1f)
                    onSeekChange((f * safeDur).toLong())
                },
                onDragEnd = {
                    dragging = 0f
                    onSeekFinish(valueMs)
                },
                onDragCancel = {
                    dragging = 0f
                    onSeekFinish(valueMs)
                },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    val f = (change.position.x / widthPx).coerceIn(0f, 1f)
                    onSeekChange((f * safeDur).toLong())
                }
            )
        }

    val accent = if (style == SeekbarStyle.CLASSIC) Color.White else MaterialTheme.colorScheme.primary
    val effectiveActive = if (style == SeekbarStyle.CLASSIC) activeColor else accent

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .then(touchModifier)
    ) {
        val cy = size.height / 2f
        val thumbX = fraction * size.width
        val isDragging = dragging > 0.5f

        when (style) {
            SeekbarStyle.CLASSIC -> {
                val trackH = if (isDragging) 6.5.dp.toPx() else 5.dp.toPx()
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH / 2f)
                )
                if (thumbX > 1f) {
                    drawRoundRect(
                        color = effectiveActive,
                        topLeft = Offset(0f, cy - trackH / 2f),
                        size = Size(thumbX, trackH),
                        cornerRadius = CornerRadius(trackH / 2f)
                    )
                }
                // Crisp vertical pill thumb matching Liquid Glass 2.0 reference
                val capW = if (isDragging) 6.5.dp.toPx() else 4.5.dp.toPx()
                val capH = if (isDragging) 24.dp.toPx() else 20.dp.toPx()
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(thumbX - capW / 2f, cy - capH / 2f),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(capW / 2f)
                )
            }

            SeekbarStyle.PILL -> {
                val trackH = if (isDragging) 12.dp.toPx() else 9.dp.toPx()
                drawRoundRect(
                    color = inactiveColor,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(size.width, trackH),
                    cornerRadius = CornerRadius(trackH / 2f)
                )
                if (thumbX > 1f) {
                    drawRoundRect(
                        color = effectiveActive,
                        topLeft = Offset(0f, cy - trackH / 2f),
                        size = Size(thumbX, trackH),
                        cornerRadius = CornerRadius(trackH / 2f)
                    )
                }
                val capW = if (isDragging) 6.5.dp.toPx() else 5.dp.toPx()
                val capH = if (isDragging) 24.dp.toPx() else 20.dp.toPx()
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(thumbX - capW / 2f, cy - capH / 2f),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(capW / 2f)
                )
            }

            SeekbarStyle.WAVE -> {
                val trackH = 4.5.dp.toPx()
                if (thumbX < size.width) {
                    drawLine(
                        color = inactiveColor,
                        start = Offset(thumbX, cy),
                        end = Offset(size.width, cy),
                        strokeWidth = trackH,
                        cap = StrokeCap.Round
                    )
                }
                if (thumbX > 2f) {
                    val amp = if (isPlaying && !isDragging) 3.8.dp.toPx() else 0.7.dp.toPx()
                    val wavelength = 28.dp.toPx()
                    val path = Path()
                    val step = 3.dp.toPx()
                    var x = 0f
                    path.moveTo(0f, cy + sin(wavePhase) * amp)
                    while (x <= thumbX) {
                        val y = cy + sin((x / wavelength) * (2f * PI.toFloat()) - wavePhase) * amp
                        path.lineTo(x, y)
                        x += step
                    }
                    path.lineTo(thumbX, cy)
                    drawPath(
                        path = path,
                        color = effectiveActive,
                        style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                val capW = if (isDragging) 6.dp.toPx() else 4.5.dp.toPx()
                val capH = if (isDragging) 24.dp.toPx() else 20.dp.toPx()
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(thumbX - capW / 2f, cy - capH / 2f),
                    size = Size(capW, capH),
                    cornerRadius = CornerRadius(capW / 2f)
                )
            }
        }

        // Subtle chapter tick marks
        chapters.take(28).forEach { ch ->
            val f = (ch.startMs.toFloat() / safeDur).coerceIn(0.01f, 0.99f)
            val cx = f * size.width
            val markerColor = if (ch.kind == "intro" || ch.kind == "outro") Color(0xFFFBBF24) else Color.White.copy(0.65f)
            drawLine(
                color = markerColor,
                start = Offset(cx, cy - 5.5.dp.toPx()),
                end = Offset(cx, cy + 5.5.dp.toPx()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // A-B Loop markers
        abStartMs?.let { a ->
            val fx = (a.toFloat() / safeDur).coerceIn(0.01f, 0.99f) * size.width
            drawCircle(Color(0xFF34D399), radius = 4.5.dp.toPx(), center = Offset(fx, cy))
        }
        abEndMs?.let { b ->
            val fx = (b.toFloat() / safeDur).coerceIn(0.01f, 0.99f) * size.width
            drawCircle(Color(0xFFFB7185), radius = 4.5.dp.toPx(), center = Offset(fx, cy))
        }
    }
}
