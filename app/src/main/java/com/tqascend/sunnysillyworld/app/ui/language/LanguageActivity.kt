package com.tqascend.sunnysillyworld.app.ui.language

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import com.tqascend.sunnysillyworld.app.ui.common.FloatingBubbles
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.base.open
import com.tqascend.sunnysillyworld.app.ui.base.NativeInline
import com.tqascend.sunnysillyworld.app.ui.common.AppBarShell
import com.tqascend.sunnysillyworld.app.ui.common.AppBarTitle
import com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText
import com.tqascend.sunnysillyworld.app.ui.common.BackButton
import com.tqascend.sunnysillyworld.app.ui.onboarding.intro.IntroActivity
import com.tqascend.sunnysillyworld.app.util.Lang
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class LanguageActivity : com.tqascend.sunnysillyworld.app.ui.base.BaseActivity() {
    override val nativeInline =
        com.tqascend.sunnysillyworld.app.ui.base.NativeInline(R.string.native_language)
    private val firstRun by lazy { intent.getBooleanExtra(EXTRA_FIRST_RUN, false) }

    @Composable
    override fun ScreenContent() {
        LanguageScreen(
            firstRun = firstRun,
            onDone = { showInter { if (firstRun) open(com.tqascend.sunnysillyworld.app.ui.onboarding.intro.IntroActivity::class.java, finishSelf = true) else finish() } },
            onBack = { finish() }
        )
    }

    companion object { const val EXTRA_FIRST_RUN = "first_run" }
}

@Composable
fun LanguageScreen(firstRun: Boolean, onDone: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val current = remember { com.tqascend.sunnysillyworld.app.util.Lang.current(ctx) }
    var selected by remember { mutableStateOf(if (firstRun) "" else current) }
    val list = remember { com.tqascend.sunnysillyworld.app.util.Lang.supported.sortedByDescending { it.first == current } }
    if (!firstRun) BackHandler(onBack = onBack)
    val spin by rememberInfiniteTransition(label = "g").animateFloat(-8f, 8f, infiniteRepeatable(tween(1600), RepeatMode.Reverse), label = "r")

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFFF3F6FB))) {
        // màn thấp (máy nhỏ + quảng cáo native ở dưới, hoặc tablet nằm ngang): thu gọn phần đầu để danh sách còn chỗ
        val compact = maxHeight < 560.dp
        // đầu trang cong màu cam có quả địa cầu
        Box(
            Modifier.fillMaxWidth().height(if (compact) 150.dp else 230.dp)
                .background(Brush.linearGradient(listOf(Color(0xFFFF9800), Color(0xFFFF5722))), RoundedCornerShape(bottomStart = 48.dp, bottomEnd = 48.dp))
        ) { com.tqascend.sunnysillyworld.app.ui.common.FloatingBubbles(count = 10) }
        Column(
            Modifier.align(Alignment.TopCenter).safeDrawingPadding().widthIn(max = 560.dp).fillMaxSize().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            com.tqascend.sunnysillyworld.app.ui.common.AppBarShell(
                left = {
                    if (firstRun) Spacer(Modifier.size(44.dp)) else com.tqascend.sunnysillyworld.app.ui.common.BackButton(
                        onBack
                    )
                },
                center = {
                    com.tqascend.sunnysillyworld.app.ui.common.AppBarTitle(
                        stringResource(R.string.language_title),
                        Color.White
                    )
                }
            )
            if (!compact) {
                Box(Modifier.size(80.dp).shadow(14.dp, CircleShape).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Text("🌍", fontSize = 46.sp, modifier = Modifier.rotate(spin))
                }
                Spacer(Modifier.height(8.dp))
            }
            com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                stringResource(R.string.language_desc),
                fontSize = 15.sp,
                minFontSize = 11.sp,
                maxLines = 2,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(if (compact) 14.dp else 28.dp))
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 4.dp, bottom = 16.dp, start = 2.dp, end = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(list, key = { it.first }) { (code, label) ->
                    val on = code == selected
                    val shape = RoundedCornerShape(22.dp)
                    val scale by animateFloatAsState(if (on) 1.03f else 1f, spring(0.5f), label = "s")
                    Row(
                        Modifier.fillMaxWidth().scale(scale).shadow(if (on) 10.dp else 4.dp, shape)
                            .background(Color.White, shape)
                            .border(BorderStroke(if (on) 3.dp else 0.dp, if (on) Color(0xFFFF7043) else Color.Transparent), shape)
                            .clip(shape).clickable { selected = code }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(44.dp).background(Color(0xFFFFF3E0), CircleShape), contentAlignment = Alignment.Center) {
                            Text(label.substringBefore(' '), fontSize = 26.sp)
                        }
                        Spacer(Modifier.width(16.dp))
                        com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                            label.substringAfter(' ').trim(),
                            Modifier.weight(1f),
                            fontSize = 19.sp,
                            minFontSize = 13.sp,
                            color = Color(0xFF263238),
                            fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold
                        )
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(if (on) Color(0xFFFF7043) else Color.Transparent)
                                .border(BorderStroke(2.dp, if (on) Color(0xFFFF7043) else Color(0xFFCFD8DC)), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { if (on) Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
            val enabled = selected.isNotEmpty()
            Box(
                Modifier.fillMaxWidth().height(56.dp).shadow(if (enabled) 10.dp else 0.dp, CircleShape)
                    .background(
                        if (enabled) Brush.horizontalGradient(listOf(Color(0xFFFF9800), Color(0xFFFF5722)))
                        else Brush.horizontalGradient(listOf(Color(0xFFCFD8DC), Color(0xFFCFD8DC))), CircleShape
                    )
                    .clip(CircleShape).clickable(enabled = enabled) { com.tqascend.sunnysillyworld.app.util.Lang.set(ctx, selected); onDone() },
                contentAlignment = Alignment.Center
            ) {
                com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                    stringResource(R.string.btn_continue) + "  ➜",
                    Modifier.padding(horizontal = 16.dp),
                    color = Color.White,
                    fontSize = 18.sp,
                    minFontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
