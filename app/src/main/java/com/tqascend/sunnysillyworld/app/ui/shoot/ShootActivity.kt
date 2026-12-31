package com.tqascend.sunnysillyworld.app.ui.shoot

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.data.Game
import com.tqascend.sunnysillyworld.app.data.ScoreRepo
import com.tqascend.sunnysillyworld.app.model.Config
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.common.BackButton
import com.tqascend.sunnysillyworld.app.ui.common.Pill
import com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText
import com.tqascend.sunnysillyworld.app.ui.common.ResultButtons
import com.tqascend.sunnysillyworld.app.ui.common.ResultOverlay
import com.tqascend.sunnysillyworld.app.ui.common.drawLabel
import com.tqascend.sunnysillyworld.app.ui.common.rememberGameLoop
import com.tqascend.sunnysillyworld.app.util.Sfx
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Game bắn bóng: màn hình ngang, bên trái xoay tâm súng, bên phải nút bắn. */
@AndroidEntryPoint
class ShootActivity : com.tqascend.sunnysillyworld.app.ui.base.BaseActivity() {
    override val guestGameKey = "shoot"   // chế độ khách: chơi thử vài phút rồi phải đăng nhập
    override val requireNetwork = true   // mất mạng lúc đang chơi → dừng game + hộp thoại bật mạng
    @Inject lateinit var repo: com.tqascend.sunnysillyworld.app.data.ScoreRepo
    override val immersive = true
    override val freeRotationOnTablet = false

    @Composable
    override fun ScreenContent() {
        // kỷ lục cũ của người chơi (đã đăng nhập: kéo từ server; chơi tạm: điểm tạm trên máy)
        val best = repo.score.collectAsState(com.tqascend.sunnysillyworld.app.data.ScoreEntity()).value.bestShoot
        ShootScreen(
            best = best,
            onPoints = { repo.addAsync(it) },          // cộng dồn ngay vào tổng điểm (Room)
            onRoundEnd = { repo.recordBestAsync(com.tqascend.sunnysillyworld.app.data.Game.SHOOT, it) },
            onExit = ::finish
        )
    }
}

private class Ball(var x: Float, var y: Float, val r: Float, var vx: Float, val baseY: Float, val color: Color, val points: Int) {
    val phase = Random.nextFloat() * 6.28f
}
private class Bullet(var x: Float, var y: Float, val vx: Float, val vy: Float)
private class Spark(val x: Float, val y: Float, val vx: Float, val vy: Float, val color: Color) { var t = 0f }
private class Popup(val x: Float, val y: Float, val text: String) { var t = 0f }

private val ballColors = listOf(Color(0xFFEF5350), Color(0xFF42A5F5), Color(0xFF66BB6A), Color(0xFFFFCA28), Color(0xFFAB47BC), Color(0xFFFF7043), Color(0xFF26C6DA))

private class ShootState(val onPoints: (Int) -> Unit) {
    var w = 1f; var h = 1f
    /** Đơn vị kích thước = cạnh ngắn của màn: bóng/súng không to quá khổ khi màn dọc (tablet Android 16 bỏ qua khoá xoay). */
    val u get() = minOf(w, h)
    /** Mép dưới thanh điểm phía trên (px): bóng sinh ra dưới mức này để không bị che. */
    var topPad = 0f
    var angle by mutableFloatStateOf(90f)       // độ: 0 = sang phải, 90 = thẳng lên
    var score by mutableIntStateOf(0)
    var timeLeft by mutableFloatStateOf(com.tqascend.sunnysillyworld.app.model.Config.SHOOT_ROUND_SEC.toFloat())
    var over by mutableStateOf(false)
    var firing = false
    var time = 0f; var cooldown = 0f; var recoil = 0f; var flash = 0f; var spawnT = 0f
    val balls = mutableListOf<Ball>()
    val bullets = mutableListOf<Bullet>()
    val sparks = mutableListOf<Spark>()
    val popups = mutableListOf<Popup>()

    val gunX get() = w / 2
    val gunY get() = h * 0.92f
    val barrel get() = u * 0.16f
    private fun dir() = Math.toRadians(angle.toDouble()).let { Offset(cos(it).toFloat(), -sin(it).toFloat()) }
    fun muzzle(): Offset { val d = dir(); return Offset(gunX + d.x * (barrel - recoil * 40f), gunY + d.y * (barrel - recoil * 40f)) }

    fun reset() {
        score = 0; timeLeft = com.tqascend.sunnysillyworld.app.model.Config.SHOOT_ROUND_SEC.toFloat(); over = false
        balls.clear(); bullets.clear(); sparks.clear(); popups.clear()
    }

    private fun spawn() {
        val big = Random.nextInt(3)
        val r = u * listOf(0.045f, 0.065f, 0.09f)[big]
        val points = 3 - big                       // bóng càng nhỏ càng nhiều điểm
        val fromLeft = Random.nextBoolean()
        val speed = w * (0.12f + Random.nextFloat() * 0.18f) * (1f + (com.tqascend.sunnysillyworld.app.model.Config.SHOOT_ROUND_SEC - timeLeft) / 90f)
        val minY = maxOf(h * 0.12f, topPad + r + u * 0.04f)
        val maxY = maxOf(minY, h * 0.62f)
        val y = minY + Random.nextFloat() * (maxY - minY)
        balls += Ball(if (fromLeft) -r else w + r, y, r, if (fromLeft) speed else -speed, y, ballColors.random(), points)
    }

    private fun fire() {
        val d = dir(); val m = muzzle(); val v = h * 2.2f
        bullets += Bullet(m.x, m.y, d.x * v, d.y * v)
        com.tqascend.sunnysillyworld.app.util.Sfx.play(com.tqascend.sunnysillyworld.app.util.Sfx.SHOT, rate = 0.9f + Random.nextFloat() * 0.2f)
        cooldown = 0.22f; recoil = 0.12f; flash = 0.07f
    }

    fun update(dt: Float) {
        time += dt
        recoil = maxOf(0f, recoil - dt); flash = maxOf(0f, flash - dt); cooldown -= dt
        sparks.forEach { it.t += dt }; sparks.removeAll { it.t > 0.6f }
        popups.forEach { it.t += dt }; popups.removeAll { it.t > 0.8f }
        if (over) return
        timeLeft -= dt
        if (timeLeft <= 0f) { timeLeft = 0f; over = true; firing = false; com.tqascend.sunnysillyworld.app.util.Sfx.play(
            com.tqascend.sunnysillyworld.app.util.Sfx.DING); return }
        if (firing && cooldown <= 0f) fire()
        spawnT -= dt
        if (spawnT <= 0f && balls.size < 7) { spawn(); spawnT = 0.5f + Random.nextFloat() * 0.7f }
        balls.forEach { b -> b.x += b.vx * dt; b.y = b.baseY + sin(time * 2f + b.phase) * u * 0.04f }
        balls.removeAll { it.x < -it.r * 2 || it.x > w + it.r * 2 }
        val bi = bullets.iterator()
        while (bi.hasNext()) {
            val b = bi.next()
            b.x += b.vx * dt; b.y += b.vy * dt
            if (b.x < -20 || b.x > w + 20 || b.y < -20) { bi.remove(); continue }
            val hit = balls.firstOrNull { hypot(it.x - b.x, it.y - b.y) < it.r }
            if (hit != null) {
                bi.remove(); balls.remove(hit)
                score += hit.points; onPoints(hit.points)
                com.tqascend.sunnysillyworld.app.util.Sfx.play(com.tqascend.sunnysillyworld.app.util.Sfx.POP)
                repeat(12) { i ->
                    val a = i / 12f * 6.283f
                    sparks += Spark(hit.x, hit.y, cos(a) * u * 0.5f, sin(a) * u * 0.5f, hit.color)
                }
                popups += Popup(hit.x, hit.y, "+${hit.points}")
            }
        }
    }

    /** Điểm tia ngắm chạm bóng đầu tiên (hoặc mép màn hình). */
    fun aimEnd(): Pair<Offset, Boolean> {
        val m = muzzle(); val d = dir()
        var best = Float.MAX_VALUE
        balls.forEach { b ->
            val fx = b.x - m.x; val fy = b.y - m.y
            val t = fx * d.x + fy * d.y
            if (t > 0) {
                val dist2 = fx * fx + fy * fy - t * t
                if (dist2 < b.r * b.r) best = minOf(best, t - sqrt(b.r * b.r - dist2))
            }
        }
        if (best != Float.MAX_VALUE) return Offset(m.x + d.x * best, m.y + d.y * best) to true
        val tx = if (d.x > 0) (w - m.x) / d.x else if (d.x < 0) -m.x / d.x else Float.MAX_VALUE
        val ty = if (d.y < 0) -m.y / d.y else Float.MAX_VALUE
        val t = minOf(tx, ty)
        return Offset(m.x + d.x * t, m.y + d.y * t) to false
    }
}

@Composable
private fun ShootScreen(best: Int, onPoints: (Int) -> Unit, onRoundEnd: (Int) -> Unit, onExit: () -> Unit) {
    val st = remember { ShootState(onPoints) }
    val frame = com.tqascend.sunnysillyworld.app.ui.common.rememberGameLoop(st) {
        st.update(it)
    }
    LaunchedEffect(st.over) { if (st.over) onRoundEnd(st.score) }
    // ghi kỷ lục ngay khi vượt (thoát giữa chừng vẫn giữ)
    LaunchedEffect(st.score) { if (st.score > best) onRoundEnd(st.score) }
    val density = LocalDensity.current
    st.topPad = WindowInsets.safeDrawing.getTop(density) + with(density) { 68.dp.toPx() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // cần ngắm / nút bắn theo cạnh ngắn của màn: máy nhỏ không che hết màn, tablet thì to hơn cho dễ bấm
        val dial = (minOf(maxWidth, maxHeight) * 0.4f).coerceIn(112.dp, 190.dp)
        Canvas(Modifier.fillMaxSize()) {
            frame.longValue
            st.w = size.width; st.h = size.height
            drawScene(st)
        }
        // trên: back, điểm, thời gian
        Row(Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            com.tqascend.sunnysillyworld.app.ui.common.BackButton(onExit)
            Spacer(Modifier.weight(1f))
            com.tqascend.sunnysillyworld.app.ui.common.Pill("🏆 ${stringResource(R.string.best_score, maxOf(best, st.score))}", color = Color(0xFF6D4C41), modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(10.dp))
            com.tqascend.sunnysillyworld.app.ui.common.Pill(
                stringResource(
                    R.string.score,
                    st.score
                ), modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(Modifier.width(10.dp))
            com.tqascend.sunnysillyworld.app.ui.common.Pill(
                modifier = Modifier.weight(
                    1f,
                    fill = false
                ),
                text = stringResource(R.string.time_left, st.timeLeft.toInt()),
                color = if (st.timeLeft < 10) Color(0xFFD50000) else Color(0xFF1565C0)
            )
        }
        // trái: vòng xoay tâm súng
        AimDial(st.angle, dial, Modifier.align(Alignment.BottomStart).safeDrawingPadding().padding(12.dp)) { st.angle = it }
        // phải: nút bắn (giữ để bắn liên tục)
        FireButton(dial * 0.8f, Modifier.align(Alignment.BottomEnd).safeDrawingPadding().padding(16.dp)) { st.firing = it }

        if (st.over) {
            com.tqascend.sunnysillyworld.app.ui.common.ResultOverlay(
                "🎯",
                stringResource(R.string.time_up),
                stringResource(R.string.your_score, st.score)
            ) {
                com.tqascend.sunnysillyworld.app.ui.common.ResultButtons(
                    Triple(stringResource(R.string.home), Color(0xFF78909C), onExit),
                    Triple(stringResource(R.string.play_again), Color(0xFFFF8A3D), { st.reset() })
                )
            }
        }
    }
}

@Composable
private fun AimDial(angle: Float, dialSize: Dp, modifier: Modifier, onAngle: (Float) -> Unit) {
    Box(
        modifier.size(dialSize).shadow(6.dp, CircleShape).background(Color.White, CircleShape)
            .pointerInput(Unit) {
                fun set(p: Offset) {
                    val cx = size.width / 2f; val cy = size.height / 2f
                    var a = Math.toDegrees(atan2((cy - p.y).toDouble(), (p.x - cx).toDouble())).toFloat()
                    if (a < -90f) a += 360f                    // phía dưới bên trái -> coi như 180+
                    onAngle(a.coerceIn(10f, 170f))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    set(down.position); down.consume()
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        set(c.position); c.consume()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize().padding(10.dp)) {
            val c = center; val r = size.minDimension / 2
            drawArc(Color(0xFFFFCDD2), 180f, 180f, false, topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r), style = Stroke(14f, cap = StrokeCap.Round))
            val rad = Math.toRadians(angle.toDouble())
            val k = Offset(c.x + cos(rad).toFloat() * r, c.y - sin(rad).toFloat() * r)
            drawLine(Color(0xFFD50000), c, k, 6f, cap = StrokeCap.Round)
            drawCircle(Color(0xFFD50000), 16f, k)
            drawCircle(Color.White, 6f, k)
            drawCircle(Color(0xFF455A64), 10f, c)
        }
        Text(stringResource(R.string.aim), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF455A64), maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = dialSize * 0.15f))
    }
}

@Composable
private fun FireButton(btnSize: Dp, modifier: Modifier, onFiring: (Boolean) -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        modifier.size(if (pressed) btnSize * 0.93f else btnSize).shadow(8.dp, CircleShape)
            .background(Brush.radialGradient(listOf(Color(0xFFFF5252), Color(0xFFB71C1C))), CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume()
                    pressed = true; onFiring(true)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        c.consume()
                        if (!c.pressed) break
                    }
                    pressed = false; onFiring(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🔥", fontSize = (btnSize.value * 0.28f).sp)
            com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                stringResource(R.string.fire),
                Modifier.widthIn(max = btnSize * 0.8f),
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (btnSize.value * 0.15f).sp,
                minFontSize = 10.sp
            )
        }
    }
}

private fun DrawScope.drawScene(st: ShootState) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF81D4FA), Color(0xFFE1F5FE))))
    // mây trôi
    for (i in 0 until 4) {
        val cx = ((i * 0.3f + st.time * 0.01f * (i + 1)) % 1.3f - 0.15f) * w
        val cy = h * (0.12f + i * 0.09f); val u = st.u
        drawCircle(Color.White.copy(alpha = 0.8f), u * 0.05f, Offset(cx, cy))
        drawCircle(Color.White.copy(alpha = 0.8f), u * 0.07f, Offset(cx + u * 0.06f, cy - u * 0.02f))
        drawCircle(Color.White.copy(alpha = 0.8f), u * 0.05f, Offset(cx + u * 0.12f, cy))
    }
    drawRect(Color(0xFF8BC34A), Offset(0f, h * 0.9f), Size(w, h * 0.1f))

    // bóng
    st.balls.forEach { b ->
        drawLine(Color(0xFF616161), Offset(b.x, b.y + b.r), Offset(b.x + sin(st.time * 3 + b.phase) * 6f, b.y + b.r * 2f), 2f)
        drawCircle(Brush.radialGradient(listOf(Color.White, b.color, b.color.copy(red = b.color.red * 0.7f, green = b.color.green * 0.7f, blue = b.color.blue * 0.7f)),
            center = Offset(b.x - b.r * 0.35f, b.y - b.r * 0.35f), radius = b.r * 1.6f), b.r, Offset(b.x, b.y))
        drawLabel("${b.points}", b.x, b.y, b.r * 0.8f, Color.White, stroke = null)
    }

    // tia ngắm đỏ + tâm ngắm
    val m = st.muzzle()
    val (end, onBall) = st.aimEnd()
    drawLine(Color(0xCCFF1744), m, end, 4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), -st.time * 60f), cap = StrokeCap.Round)
    val rr = st.u * (if (onBall) 0.035f else 0.025f)
    drawCircle(Color(0xFFFF1744), rr, end, style = Stroke(4f))
    drawLine(Color(0xFFFF1744), Offset(end.x - rr * 1.6f, end.y), Offset(end.x - rr * 0.5f, end.y), 4f)
    drawLine(Color(0xFFFF1744), Offset(end.x + rr * 0.5f, end.y), Offset(end.x + rr * 1.6f, end.y), 4f)
    drawLine(Color(0xFFFF1744), Offset(end.x, end.y - rr * 1.6f), Offset(end.x, end.y - rr * 0.5f), 4f)
    drawLine(Color(0xFFFF1744), Offset(end.x, end.y + rr * 0.5f), Offset(end.x, end.y + rr * 1.6f), 4f)

    // đạn
    st.bullets.forEach { b ->
        drawCircle(Color(0xFFFFD600), st.u * 0.012f, Offset(b.x, b.y))
        drawLine(Color(0x88FF9800), Offset(b.x, b.y), Offset(b.x - b.vx * 0.03f, b.y - b.vy * 0.03f), st.u * 0.012f, cap = StrokeCap.Round)
    }

    // súng (xoay quanh chân đế)
    val u = st.u
    val gx = st.gunX; val gy = st.gunY; val bl = st.barrel; val bw = u * 0.055f
    rotate(-st.angle, Offset(gx, gy)) {
        val back = st.recoil * 40f
        drawRoundRect(Color(0xFF37474F), Offset(gx - back, gy - bw / 2), Size(bl, bw), CornerRadius(bw / 3))
        drawRoundRect(Color(0xFF263238), Offset(gx + bl - bw * 0.6f - back, gy - bw * 0.65f), Size(bw * 0.6f, bw * 1.3f), CornerRadius(6f))
        if (st.flash > 0f) {
            drawCircle(Color(0xFFFFEB3B), bw * 0.9f, Offset(gx + bl + bw * 0.4f - back, gy))
            drawCircle(Color(0xFFFF9800), bw * 0.55f, Offset(gx + bl + bw * 0.4f - back, gy))
        }
    }
    drawCircle(Color(0xFF546E7A), u * 0.07f, Offset(gx, gy))
    drawCircle(Color(0xFF90A4AE), u * 0.035f, Offset(gx, gy))
    drawRect(Color(0xFF455A64), Offset(gx - u * 0.09f, gy + u * 0.02f), Size(u * 0.18f, u * 0.06f))

    // hạt nổ + điểm bay lên
    st.sparks.forEach { s -> drawCircle(s.color.copy(alpha = 1f - s.t / 0.6f), u * 0.012f, Offset(s.x + s.vx * s.t, s.y + s.vy * s.t + 300f * s.t * s.t)) }
    st.popups.forEach { p -> drawLabel(p.text, p.x, p.y - p.t * h * 0.12f, u * 0.06f, Color(0xFFFF6F00), 1f - p.t / 0.8f) }
}
