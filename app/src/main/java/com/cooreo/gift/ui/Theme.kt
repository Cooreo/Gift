package com.cooreo.gift.ui

import android.animation.ValueAnimator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

object GiftColors {
    val nightTop = Color(0xFF1A1F6B)
    val nightMid = Color(0xFF121747)
    val nightBottom = Color(0xFF0B0E3A)
    val white = Color(0xFFF9F8FF)
    val muted = Color(0xFFB9BCE2)
    val mutedDark = Color(0xFF72769F)
    val glass = Color(0x553A4184)
    val glassStrong = Color(0xAA252C6C)
    val menstrual = Color(0xFFF19BB9)
    val follicular = Color(0xFF9FE1D5)
    val fertile = Color(0xFFC6B6FF)
    val ovulation = Color(0xFFFFD17A)
    val luteal = Color(0xFF8FA6F7)
    val pms = Color(0xFFDCA4E8)
    val accentLavender = Color(0xFFC5BCFF)
    val accentRose = Color(0xFFF2A5C4)
    val accentMint = Color(0xFF9FE1D5)
    val ink = Color(0xFF16183F)
    val sheet = Color(0xFFF9F8FF)
}

fun accentFor(name: String): Color = when (name) {
    "rose" -> GiftColors.accentRose
    "mint" -> GiftColors.accentMint
    else -> GiftColors.accentLavender
}

@Composable
fun GiftTheme(accent: String = "lavender", content: @Composable () -> Unit) {
    val primary = accentFor(accent)
    val colors = darkColorScheme(
        primary = primary,
        onPrimary = GiftColors.nightBottom,
        secondary = GiftColors.fertile,
        onSecondary = GiftColors.nightBottom,
        background = GiftColors.nightBottom,
        onBackground = GiftColors.white,
        surface = GiftColors.nightMid,
        onSurface = GiftColors.white,
        surfaceVariant = GiftColors.glassStrong,
        onSurfaceVariant = GiftColors.muted,
        error = Color(0xFFFFB4AB),
    )
    MaterialTheme(colorScheme = colors, typography = MaterialTheme.typography, content = content)
}

@Composable
fun NightSky(
    modifier: Modifier = Modifier,
    showDunes: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.background(Brush.verticalGradient(listOf(GiftColors.nightTop, GiftColors.nightMid, GiftColors.nightBottom)))) {
        Canvas(Modifier.fillMaxSize()) {
            val points = listOf(
                0.08f to 0.11f, 0.25f to 0.07f, 0.44f to 0.16f, 0.74f to 0.08f, 0.91f to 0.21f,
                0.16f to 0.31f, 0.57f to 0.29f, 0.84f to 0.38f, 0.06f to 0.56f, 0.94f to 0.55f,
                0.35f to 0.43f, 0.68f to 0.51f, 0.23f to 0.66f, 0.79f to 0.71f, 0.48f to 0.76f,
            )
            points.forEachIndexed { index, point ->
                val alpha = if (index % 3 == 0) 0.62f else 0.32f
                drawCircle(Color.White.copy(alpha = alpha), radius = if (index % 5 == 0) 1.8.dp.toPx() else 1.dp.toPx(), center = Offset(size.width * point.first, size.height * point.second))
            }
            if (showDunes) {
                val moonCenter = Offset(size.width * 0.78f, size.height * 0.25f)
                drawCircle(Color(0xFFFFF4DC).copy(alpha = 0.10f), radius = size.width * 0.17f, center = moonCenter)
                drawCircle(Color(0xFFFFF4DC).copy(alpha = 0.77f), radius = size.width * 0.09f, center = moonCenter)
                val dune = Path().apply {
                    moveTo(0f, size.height * 0.86f)
                    cubicTo(size.width * 0.18f, size.height * 0.72f, size.width * 0.34f, size.height * 0.89f, size.width * 0.52f, size.height * 0.8f)
                    cubicTo(size.width * 0.71f, size.height * 0.7f, size.width * 0.82f, size.height * 0.77f, size.width, size.height * 0.67f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(dune, Brush.verticalGradient(listOf(Color(0xFF3C3F82), Color(0xFF222752)), startY = size.height * 0.66f, endY = size.height))
                val ridge = Path().apply {
                    moveTo(0f, size.height * 0.88f)
                    cubicTo(size.width * 0.22f, size.height * 0.78f, size.width * 0.38f, size.height * 0.96f, size.width * 0.66f, size.height * 0.84f)
                    cubicTo(size.width * 0.81f, size.height * 0.79f, size.width * 0.92f, size.height * 0.85f, size.width, size.height * 0.78f)
                }
                drawPath(ridge, Color(0xFF7276B6).copy(alpha = 0.30f), style = Stroke(width = 1.3.dp.toPx()))
            }
        }
        content()
    }
}

@Composable
fun animationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) { ValueAnimator.areAnimatorsEnabled() }
}
