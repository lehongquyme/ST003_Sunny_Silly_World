package com.tqascend.sunnysillyworld.app.ui.onboarding.splash

import android.content.Context
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.base.open
import com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText
import com.tqascend.sunnysillyworld.app.ui.common.FloatingBubbles
import com.tqascend.sunnysillyworld.app.ui.home.HomeActivity
import com.tqascend.sunnysillyworld.app.ui.language.LanguageActivity
import dagger.hilt.android.AndroidEntryPoint
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

private fun Context.prefs() = getSharedPreferences("app", Context.MODE_PRIVATE)

/** Màn khởi động: chạy thanh tiến trình rồi vào Home, lần đầu thì vào luồng Ngôn ngữ → Intro → Quyền. */
@AndroidEntryPoint
class SplashActivity : com.tqascend.sunnysillyworld.app.ui.base.BaseActivity() {
    override val immersive = true
    private val navigated = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        // Splash KHÔNG hiện inter nữa: chạy xong thanh tải thì phát video quảng bá của app (res/raw/super_noads.mp4),
        // xem hết mới chuyển màn. Người dùng Premium bỏ qua video.
    }

    @Composable
    override fun ScreenContent() {
        // không có mạng thì chuyển màn ngay khi chạy xong thanh tiến trình
        SplashScreen { showPromoThenNext() }
    }

    private fun showPromoThenNext() {
        if (navigated.get() || promoStarted) return
        promoStarted = true
        if (com.tqascend.sunnysillyworld.app.util.NoAds.isActive) goNext() else playFallbackVideo(skippable = true, action = ::goNext)
    }
    private var promoStarted = false

    private fun goNext() {
        if (!navigated.compareAndSet(false, true)) return
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            if (prefs().getBoolean("onboarded", false)) open(com.tqascend.sunnysillyworld.app.ui.home.HomeActivity::class.java, finishSelf = true)
            else open(com.tqascend.sunnysillyworld.app.ui.language.LanguageActivity::class.java, finishSelf = true) { putExtra(
                com.tqascend.sunnysillyworld.app.ui.language.LanguageActivity.Companion.EXTRA_FIRST_RUN, true) }
        }
    }
}

@Composable
fun SplashScreen(onDone: () -> Unit) {
    var target by remember { mutableFloatStateOf(0f) }
    val progress by animateFloatAsState(target, tween(2200, easing = FastOutSlowInEasing), label = "splash")
    val inf = rememberInfiniteTransition(label = "s")
    val bounce by inf.animateFloat(1f, 1.08f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    val orbit by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "o")
    val wobble by inf.animateFloat(-6f, 6f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "w")
    var appear by remember { mutableStateOf(false) }
    val enter by animateFloatAsState(if (appear) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 120f), label = "e")
    LaunchedEffect(Unit) { appear = true; target = 1f; delay(2400); onDone() }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF6A1B9A), Color(0xFF8E24AA), Color(0xFFFF7043), Color(0xFFFFCA28)))),
        contentAlignment = Alignment.Center
    ) {
        // hệ số co giãn: màn nhỏ / nằm ngang thu nhỏ lại, tablet phóng to ra cho cân đối
        val k = minOf(maxWidth / 380.dp, maxHeight / 620.dp).coerceIn(0.55f, 1.5f)
        com.tqascend.sunnysillyworld.app.ui.common.FloatingBubbles(
            emojis = listOf(
                "⭐",
                "🎈",
                "🍭",
                "✨"
            )
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 420.dp * k).padding(horizontal = 24.dp, vertical = 16.dp)) {
            // logo + 4 nhân vật xoay quanh
            Box(Modifier.size(260.dp * k).scale(enter), contentAlignment = Alignment.Center) {
                val icons = listOf("😴", "🎯", "🎂", "🐸")
                icons.forEachIndexed { i, e ->
                    val a = Math.toRadians((orbit + i * 90f).toDouble())
                    Text(e, fontSize = 34.sp * k, modifier = Modifier.offset((cos(a) * 108 * k).dp, (sin(a) * 108 * k).dp))
                }
                Box(
                    Modifier.size(150.dp * k).scale(bounce).shadow(18.dp, RoundedCornerShape(44.dp * k))
                        .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFFFF3E0))), RoundedCornerShape(44.dp * k)),
                    contentAlignment = Alignment.Center
                ) { Text("🎮", fontSize = 84.sp * k, modifier = Modifier.rotate(wobble)) }
            }
            Spacer(Modifier.height(20.dp * k))
            com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                "Sunny Silly World",
                fontSize = 42.sp * k,
                minFontSize = 20.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    shadow = Shadow(
                        Color(0x66000000),
                        androidx.compose.ui.geometry.Offset(0f, 6f),
                        12f
                    )
                ),
                modifier = Modifier.scale(enter)
            )
            Text(stringResource(R.string.splash_tagline), fontSize = 17.sp, color = Color.White.copy(alpha = 0.92f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Spacer(Modifier.height(44.dp * k))
            // thanh tiến trình bo tròn, có viền
            Box(
                Modifier.fillMaxWidth(0.8f).height(22.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f)).padding(4.dp)
            ) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(progress.coerceAtLeast(0.04f)).clip(CircleShape)
                        .background(Brush.horizontalGradient(listOf(Color(0xFFFFEB3B), Color(0xFFFF9800))))
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.loading, (progress * 100).toInt()), fontSize = 14.sp, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}
