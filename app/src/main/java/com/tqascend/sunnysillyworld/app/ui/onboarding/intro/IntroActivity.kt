package com.tqascend.sunnysillyworld.app.ui.onboarding.intro

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.base.open
import com.tqascend.sunnysillyworld.app.ui.base.NativeInline
import com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText
import com.tqascend.sunnysillyworld.app.ui.common.FloatingBubbles
import com.tqascend.sunnysillyworld.app.ui.onboarding.permission.PermissionActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

@AndroidEntryPoint
class IntroActivity : com.tqascend.sunnysillyworld.app.ui.base.BaseActivity() {
    // Giống ST002: native ads_native_avg2, ẩn ở trang đầu, hiện từ trang thứ 2
    override val nativeInline =
        com.tqascend.sunnysillyworld.app.ui.base.NativeInline(
            R.string.native_intro,
            layout = com.leking.ads.R.layout.ads_native_avg2,
            shimmerLayout = com.leking.ads.R.layout.ads_shimmer_avg2
        )

    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        nativeInlineVisible.value = false
        super.onCreate(savedInstanceState)
    }

    @Composable
    override fun ScreenContent() {
        IntroScreen(onPageChanged = { nativeInlineVisible.value = it != 0 }) { open(
            com.tqascend.sunnysillyworld.app.ui.onboarding.permission.PermissionActivity::class.java, finishSelf = true) }
    }
}

private data class IntroPage(val emoji: String, val extras: List<String>, val title: Int, val desc: Int, val color: Color)

private val introPages = listOf(
    IntroPage("😴", listOf("💤", "👟", "🍅"), R.string.t_prank, R.string.intro_prank, Color(0xFF7E57C2)),
    IntroPage("🎯", listOf("🎈", "💥", "🔫"), R.string.t_shoot, R.string.intro_shoot, Color(0xFFEF5350)),
    IntroPage("🎂", listOf("🍒", "🧁", "🍰"), R.string.t_cake, R.string.intro_cake, Color(0xFFEC407A)),
    IntroPage("🐸", listOf("⬆️", "🌿", "☁️"), R.string.t_jump, R.string.intro_jump, Color(0xFF43A047))
)

@Composable
fun IntroScreen(onPageChanged: (Int) -> Unit = {}, onDone: () -> Unit) {
    val pager = rememberPagerState(pageCount = { introPages.size })
    LaunchedEffect(pager.currentPage) { onPageChanged(pager.currentPage) }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == introPages.lastIndex
    val bg by animateColorAsState(introPages[pager.currentPage].color, tween(450), label = "bg")
    val float by rememberInfiniteTransition(label = "f").animateFloat(-10f, 10f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "y")

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(bg, Color.White, 0.15f), bg, lerp(bg, Color.Black, 0.15f))))) {
        com.tqascend.sunnysillyworld.app.ui.common.FloatingBubbles()
        Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${pager.currentPage + 1}/${introPages.size}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.weight(1f))
                if (!last) Text(
                    stringResource(R.string.skip), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.22f)).clickable(onClick = onDone).padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            // hình minh hoạ lướt theo trang
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
                val p = introPages[i]
                val off = (pager.currentPage - i + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - off * 0.6f; scaleX = 1f - off * 0.2f; scaleY = 1f - off * 0.2f }, contentAlignment = Alignment.Center) {
                    // hình minh hoạ thiết kế cho khung ~340dp: thu nhỏ khi chỗ trống ít (màn nhỏ / nằm ngang), phóng to trên tablet
                    val k = (minOf(maxWidth, maxHeight) / 340.dp).coerceIn(0.4f, 1.6f)
                    val f = float * k
                    Box(Modifier.size(300.dp * k).background(Color.White.copy(alpha = 0.12f), CircleShape))
                    Box(Modifier.size(230.dp * k).background(Color.White.copy(alpha = 0.18f), CircleShape))
                    Box(
                        Modifier.size(170.dp * k).offset(y = f.dp).shadow(20.dp, CircleShape).background(Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) { Text(p.emoji, fontSize = 96.sp * k) }
                    Text(p.extras[0], fontSize = 42.sp * k, modifier = Modifier.offset((-110 * k).dp, (-100 * k - f).dp).rotate(-12f))
                    Text(p.extras[1], fontSize = 40.sp * k, modifier = Modifier.offset((115 * k).dp, (-70 * k + f).dp).rotate(10f))
                    Text(p.extras[2], fontSize = 38.sp * k, modifier = Modifier.offset((95 * k).dp, (115 * k - f).dp))
                }
            }
            // tấm thẻ nội dung phía dưới
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                    .shadow(16.dp, RoundedCornerShape(32.dp)).background(Color.White, RoundedCornerShape(32.dp))
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val p = introPages[pager.currentPage]
                com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                    stringResource(p.title),
                    fontSize = 28.sp,
                    minFontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = p.color,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                    stringResource(p.desc),
                    Modifier.heightIn(min = 44.dp),
                    fontSize = 16.sp,
                    minFontSize = 12.sp,
                    maxLines = 4,
                    textAlign = TextAlign.Center,
                    color = Color(0xFF5D4037)
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        repeat(introPages.size) { i ->
                            val w by animateDpAsState(if (i == pager.currentPage) 28.dp else 10.dp, label = "dot")
                            Box(Modifier.size(w, 10.dp).clip(CircleShape).background(if (i == pager.currentPage) p.color else Color(0xFFE0E0E0)))
                        }
                    }
                    Box(
                        Modifier.height(56.dp).widthIn(min = 56.dp).shadow(8.dp, CircleShape)
                            .background(Brush.horizontalGradient(listOf(lerp(p.color, Color.White, 0.2f), p.color)), CircleShape)
                            .clip(CircleShape)
                            .clickable { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
                            .padding(horizontal = if (last) 28.dp else 0.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                            if (last) stringResource(R.string.start) + "  ➜" else "➜",
                            color = Color.White,
                            fontSize = if (last) 18.sp else 24.sp,
                            minFontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
