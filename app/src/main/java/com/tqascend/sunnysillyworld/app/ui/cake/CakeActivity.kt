package com.tqascend.sunnysillyworld.app.ui.cake

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.data.Game
import com.tqascend.sunnysillyworld.app.data.ScoreRepo
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.common.BackButton
import com.tqascend.sunnysillyworld.app.ui.common.Pill
import com.tqascend.sunnysillyworld.app.ui.common.ResultButtons
import com.tqascend.sunnysillyworld.app.ui.common.ResultOverlay
import com.tqascend.sunnysillyworld.app.ui.common.drawEmoji
import com.tqascend.sunnysillyworld.app.ui.common.drawLabel
import com.tqascend.sunnysillyworld.app.ui.common.rememberGameLoop
import com.tqascend.sunnysillyworld.app.util.Sfx
import com.tqascend.sunnysillyworld.app.util.Str
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin

/** Game xếp bánh: bánh treo trên dây đu đưa, chạm màn hình để thả, mỗi bánh đứng vững +1 điểm. */
@AndroidEntryPoint
class CakeActivity : BaseActivity() {
    override val guestGameKey = "cake"   // chế độ khách: chơi thử vài phút rồi phải đăng nhập
    override val requireNetwork = true   // mất mạng lúc đang chơi → dừng game + hộp thoại bật mạng
    override val nativeCollapId: Int = R.string.native_cl_cake
    @Inject lateinit var repo: com.tqascend.sunnysillyworld.app.data.ScoreRepo

    @Composable
    override fun ScreenContent() {
        val best = repo.score.collectAsState(com.tqascend.sunnysillyworld.app.data.ScoreEntity()).value.bestCake
        CakeScreen(
            best = best,
            onPoint = { repo.addAsync(1) },
            onGameOver = { repo.recordBestAsync(com.tqascend.sunnysillyworld.app.data.Game.CAKE, it) },
            onExit = ::finish
        )
    }
}

private val cakeColors = listOf(
    Color(0xFFF48FB1), Color(0xFF81D4FA), Color(0xFFFFF176), Color(0xFFA5D6A7), Color(0xFFCE93D8), Color(0xFFFFAB91), Color(0xFF8D6E63)
)

private class Cake(var x: Float, var y: Float, val color: Color) { var rot = 0f }

private enum class CakePhase { SWING, FALLING, TOPPLE, LOWERING, OVER }

private class CakeState(val onPoint: () -> Unit, val onOver: (Int) -> Unit) {
    var w = 1f; var h = 1f
    /** Lề trái của vùng chơi (màn rộng thì vùng chơi giữ tỉ lệ dọc và nằm giữa). */
    var ox = 0f
    /** Mép dưới của thanh điểm phía trên (px): thanh treo bánh luôn nằm dưới mức này để không bị che. */
    var topPad = 0f
    var score by mutableIntStateOf(0)
    var phase by mutableStateOf(CakePhase.LOWERING)
    var time = 0f; var swingT = 0f; var phaseT = 0f; var camY = 0f
    var colorIdx = 0
    val stack = mutableListOf<Cake>()        // y = mép trên của bánh (toạ độ thế giới)
    var falling: Cake? = null
    var vx = 0f; var vy = 0f; var vr = 0f
    var perfectT = 0f; var started = false

    val cakeW get() = w * 0.34f
    val cakeH get() = cakeW * 0.42f
    /** Đĩa đế bánh: rộng gần gấp đôi bánh để bánh đầu tiên dễ đứng được. */
    val baseW get() = minOf(cakeW * 1.9f, w * 0.9f)
    val groundY get() = h * 0.86f
    val pivot get() = Offset(w / 2, maxOf(h * 0.16f, topPad + 30f))
    val rope get() = h * 0.2f
    private val amp = 0.62f
    private fun omega() = (2.0f + score * 0.07f).coerceAtMost(4.2f)
    fun theta() = amp * sin(swingT * omega())
    fun thetaDot() = amp * omega() * cos(swingT * omega())
    val topY get() = if (stack.isEmpty()) groundY else stack.last().y
    val topX get() = if (stack.isEmpty()) w / 2 else stack.last().x
    fun currentColor() = cakeColors[colorIdx % cakeColors.size]

    /** Vị trí bánh đang treo (toạ độ màn hình, tâm ngang + mép trên). */
    fun hanging(): Offset {
        val th = theta()
        val drop = if (phase == CakePhase.LOWERING) (1f - (phaseT / 0.45f).coerceIn(0f, 1f)) * h * 0.25f else 0f
        return Offset(pivot.x + rope * sin(th), pivot.y + rope * cos(th) - drop)
    }

    fun reset() {
        stack.clear(); falling = null; score = 0; colorIdx = 0; camY = 0f; swingT = 0f
        phase = CakePhase.LOWERING; phaseT = 0f; started = false
    }

    fun tap() {
        if (phase != CakePhase.SWING) return
        started = true
        val p = hanging()
        val th = theta()
        // giữ vận tốc tiếp tuyến của con lắc lúc thả
        vx = rope * thetaDot() * cos(th) * 0.6f
        vy = 0f
        falling = Cake(p.x, p.y + camY, currentColor())
        phase = CakePhase.FALLING; phaseT = 0f
        com.tqascend.sunnysillyworld.app.util.Sfx.play(com.tqascend.sunnysillyworld.app.util.Sfx.WHOOSH, 0.7f)
    }

    fun update(dt: Float) {
        time += dt; phaseT += dt; perfectT = maxOf(0f, perfectT - dt)
        if (phase == CakePhase.SWING || phase == CakePhase.LOWERING) swingT += dt
        if (phase == CakePhase.LOWERING && phaseT > 0.45f) { phase = CakePhase.SWING; phaseT = 0f }
        // camera: giữ đỉnh tháp ở khoảng 62% chiều cao màn hình
        val target = minOf(0f, topY - h * 0.62f)
        camY += (target - camY) * minOf(1f, dt * 4f)

        val c = falling ?: return
        val g = h * 2.8f
        when (phase) {
            CakePhase.FALLING -> {
                vy += g * dt
                c.x += vx * dt; c.y += vy * dt
                val bottom = c.y + cakeH
                if (bottom >= topY) {
                    val dx = c.x - topX
                    // bánh đầu tiên chỉ cần tâm bánh nằm trên đĩa đế; các bánh sau phải chồng lên bánh dưới
                    val tolerance = if (stack.isEmpty()) baseW * 0.5f else cakeW * 0.5f
                    if (abs(dx) <= tolerance) {
                        // đứng vững
                        c.y = topY - cakeH
                        if (abs(dx) < cakeW * 0.07f) { c.x = topX; perfectT = 1f; com.tqascend.sunnysillyworld.app.util.Sfx.play(
                            com.tqascend.sunnysillyworld.app.util.Sfx.DING) }
                        stack += c; falling = null
                        score++; onPoint()
                        com.tqascend.sunnysillyworld.app.util.Sfx.play(
                            com.tqascend.sunnysillyworld.app.util.Sfx.PLACE)
                        colorIdx++
                        phase = CakePhase.LOWERING; phaseT = 0f
                    } else {
                        // trượt khỏi tháp: lật và rơi
                        c.y = topY - cakeH
                        vr = 220f * sign(dx); vx = sign(dx) * w * 0.35f; vy = -h * 0.2f
                        phase = CakePhase.TOPPLE; phaseT = 0f
                        com.tqascend.sunnysillyworld.app.util.Sfx.play(
                            com.tqascend.sunnysillyworld.app.util.Sfx.THUD)
                    }
                }
            }
            CakePhase.TOPPLE -> {
                vy += g * dt
                c.x += vx * dt; c.y += vy * dt; c.rot += vr * dt
                if (phaseT > 1.1f) {
                    phase = CakePhase.OVER; falling = null
                    com.tqascend.sunnysillyworld.app.util.Sfx.play(
                        com.tqascend.sunnysillyworld.app.util.Sfx.FAIL)
                    onOver(score)
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun CakeScreen(best: Int, onPoint: () -> Unit, onGameOver: (Int) -> Unit, onExit: () -> Unit) {
    val st = remember { CakeState(onPoint, onGameOver) }
    LaunchedEffect(st.score) { if (st.score > best) onGameOver(st.score) }
    val frame = com.tqascend.sunnysillyworld.app.ui.common.rememberGameLoop(st) {
        st.update(it)
    }
    val density = LocalDensity.current
    st.topPad = WindowInsets.safeDrawing.getTop(density) + with(density) { 68.dp.toPx() }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { st.tap() } }) {
            frame.longValue
            // vùng chơi tối đa rộng 0.68 x chiều cao: tablet / màn ngang không làm bánh to quá khổ
            st.w = minOf(size.width, size.height * 0.68f); st.h = size.height
            st.ox = (size.width - st.w) / 2
            drawCakeScene(st)
        }
        Row(Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            com.tqascend.sunnysillyworld.app.ui.common.BackButton(onExit)
            Spacer(Modifier.weight(1f))
            com.tqascend.sunnysillyworld.app.ui.common.Pill("🏆 ${stringResource(R.string.best_score, maxOf(best, st.score))}", color = Color(0xFF6D4C41), modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(10.dp))
            com.tqascend.sunnysillyworld.app.ui.common.Pill(
                "🎂 ${
                    stringResource(
                        R.string.score,
                        st.score
                    )
                }", color = Color(0xFFC2185B)
            )
        }
        if (!st.started && st.phase != CakePhase.OVER) {
            Text(stringResource(R.string.cake_tap), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF880E4F),
                textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(top = 40.dp, start = 24.dp, end = 24.dp))
        }
        if (st.phase == CakePhase.OVER) {
            com.tqascend.sunnysillyworld.app.ui.common.ResultOverlay(
                "🍰",
                stringResource(R.string.cake_fall),
                stringResource(R.string.your_score, st.score)
            ) {
                com.tqascend.sunnysillyworld.app.ui.common.ResultButtons(
                    Triple(stringResource(R.string.home), Color(0xFF78909C), onExit),
                    Triple(stringResource(R.string.play_again), Color(0xFFEC407A), { st.reset() })
                )
            }
        }
    }
}

private fun DrawScope.drawCakeScene(st: CakeState) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFFE0F0), Color(0xFFFFF8E1))))
    // giấy dán tường chấm bi, trôi theo camera
    val dotGap = w / 6f
    val off = (-st.camY * 0.5f) % dotGap
    var yy = -dotGap + off
    while (yy < h) {
        var xx = dotGap / 2
        while (xx < w) { drawCircle(Color(0x22EC407A), 6f, Offset(xx + ((yy / dotGap).toInt() % 2) * dotGap / 2, yy)); xx += dotGap }
        yy += dotGap
    }
    val cy = -st.camY
    // bàn + đế bánh (bàn trải hết chiều ngang màn)
    val gy = st.groundY + cy
    if (gy < h + 50) {
        drawRect(Color(0xFF8D6E63), Offset(0f, gy + 12f), Size(w, h * 0.2f))
        drawRect(Color(0xFFA1887F), Offset(0f, gy + 12f), Size(w, 16f))
        // đĩa đế bánh to: mặt đĩa + viền + chân đế
        val bw = st.baseW; val th = st.cakeH * 0.22f
        drawRect(Color(0xFFB0BEC5), Offset(w / 2 - st.cakeW * 0.12f, gy + th * 0.6f), Size(st.cakeW * 0.24f, th * 1.6f))
        drawRoundRect(Color(0xFFB0BEC5), Offset(w / 2 - bw * 0.5f, gy + th * 0.35f), Size(bw, th * 0.75f), CornerRadius(th * 0.4f))
        drawRoundRect(Color(0xFFECEFF1), Offset(w / 2 - bw * 0.5f, gy - 2f), Size(bw, th * 0.6f), CornerRadius(th * 0.3f))
        drawRoundRect(Color.White.copy(alpha = 0.7f), Offset(w / 2 - bw * 0.42f, gy), Size(bw * 0.84f, th * 0.15f), CornerRadius(th * 0.1f))
    }
    translate(left = st.ox) { drawCakeGame(st, cy) }
}

/** Phần chơi (toạ độ trong vùng chơi rộng st.w). */
private fun DrawScope.drawCakeGame(st: CakeState, cy: Float) {
    val w = st.w; val h = st.h
    // tháp bánh
    st.stack.forEachIndexed { i, c -> drawCake(c.x, c.y + cy, st.cakeW, st.cakeH, c.color, 0f, top = i == st.stack.lastIndex) }
    // bánh đang rơi
    st.falling?.let { c -> drawCake(c.x, c.y + cy, st.cakeW, st.cakeH, c.color, c.rot, top = true) }

    // thanh treo + dây + bánh đang đu
    val p = st.pivot
    drawRoundRect(Color(0xFF6D4C41), Offset(w * 0.2f, p.y - 26f), Size(w * 0.6f, 20f), CornerRadius(10f))
    drawCircle(Color(0xFF424242), 12f, p)
    if (st.phase == CakePhase.SWING || st.phase == CakePhase.LOWERING) {
        val hp = st.hanging()
        drawLine(Color(0xFF5D4037), p, hp, 5f)
        drawCircle(Color(0xFF9E9E9E), 9f, hp, style = Stroke(4f))
        val tilt = Math.toDegrees(-st.theta().toDouble()).toFloat()
        rotate(tilt, hp) { drawCake(hp.x, hp.y + 8f, st.cakeW, st.cakeH, st.currentColor(), 0f, top = true) }
    } else {
        drawLine(Color(0xFF5D4037), p, Offset(p.x, p.y + st.rope * 0.4f), 5f)
    }
    if (st.perfectT > 0f) drawLabel(com.tqascend.sunnysillyworld.app.util.Str.get(R.string.perfect), w / 2, h * 0.42f - (1f - st.perfectT) * h * 0.06f, w * 0.09f, Color(0xFFFF6F00), st.perfectT)
}

/** Bánh kem: (x = tâm ngang, y = mép trên). */
private fun DrawScope.drawCake(x: Float, y: Float, cw: Float, ch: Float, color: Color, rot: Float, top: Boolean) {
    rotate(rot, Offset(x, y + ch / 2)) {
        val left = x - cw / 2
        drawRoundRect(Color(0xFFD7A86E), Offset(left, y + ch * 0.25f), Size(cw, ch * 0.75f), CornerRadius(ch * 0.15f))
        drawRect(Color(0xFFFFF3E0), Offset(left, y + ch * 0.58f), Size(cw, ch * 0.1f))
        drawRoundRect(color, Offset(left - 3f, y), Size(cw + 6f, ch * 0.34f), CornerRadius(ch * 0.17f))
        // kem chảy
        val n = 6
        for (i in 0 until n) {
            val dx = left + cw * (i + 0.5f) / n
            drawCircle(color, ch * 0.09f, Offset(dx, y + ch * 0.34f + (if (i % 2 == 0) ch * 0.06f else 0f)))
        }
        drawRoundRect(Color(0xFF6D4C41).copy(alpha = 0.25f), Offset(left, y + ch * 0.9f), Size(cw, ch * 0.1f), CornerRadius(ch * 0.05f))
        if (top) drawEmoji("🍒", x, y - ch * 0.12f, ch * 0.45f)
    }
}
