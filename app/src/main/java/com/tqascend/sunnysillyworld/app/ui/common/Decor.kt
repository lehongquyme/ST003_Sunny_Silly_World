package com.tqascend.sunnysillyworld.app.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private class Bubble(val x: Float, val y0: Float, val r: Float, val speed: Float, val phase: Float, val emoji: String?)

/** Nền trang trí: bong bóng trong suốt và emoji trôi chậm lên trên (dùng cho Splash / Intro / Permission). */
@Composable
fun FloatingBubbles(modifier: Modifier = Modifier, emojis: List<String> = emptyList(), count: Int = 14, tint: Color = Color.White) {
    val items = remember(emojis) {
        val rnd = Random(11)
        List(count) { i ->
            Bubble(rnd.nextFloat(), rnd.nextFloat(), 10f + rnd.nextFloat() * 36f, 0.4f + rnd.nextFloat() * 0.6f, rnd.nextFloat() * 6.28f,
                if (emojis.isNotEmpty() && i % 3 == 0) emojis[i / 3 % emojis.size] else null)
        }
    }
    val t = rememberInfiniteTransition(label = "bubbles").animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing)), label = "t")
    Canvas(modifier.fillMaxSize()) {
        val tv = t.value
        items.forEach { b ->
            val y = (((b.y0 - tv * b.speed) % 1f) + 1f) % 1f * (size.height + 120f) - 60f
            val x = b.x * size.width + sin(tv * 2 * PI.toFloat() * 3 + b.phase) * 24f
            if (b.emoji != null) drawEmoji(b.emoji, x, y, b.r * 2.2f, 0.85f)
            else {
                drawCircle(tint.copy(alpha = 0.18f), b.r * 1.4f, Offset(x, y))
                drawCircle(tint.copy(alpha = 0.35f), b.r * 0.35f, Offset(x - b.r * 0.4f, y - b.r * 0.4f))
            }
        }
    }
}
