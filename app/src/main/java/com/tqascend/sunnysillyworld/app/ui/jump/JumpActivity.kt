package com.tqascend.sunnysillyworld.app.ui.jump

import android.content.Intent
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.style.TextAlign
import com.tqascend.sunnysillyworld.app.ui.common.HoldButton
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.data.Game
import com.tqascend.sunnysillyworld.app.data.ScoreRepo
import com.tqascend.sunnysillyworld.app.model.Animal
import com.tqascend.sunnysillyworld.app.model.Animals
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.common.BackButton
import com.tqascend.sunnysillyworld.app.ui.common.BigButton
import com.tqascend.sunnysillyworld.app.ui.common.Pill
import com.tqascend.sunnysillyworld.app.ui.common.ResultButtons
import com.tqascend.sunnysillyworld.app.ui.common.ResultOverlay
import com.tqascend.sunnysillyworld.app.ui.common.drawEmoji
import com.tqascend.sunnysillyworld.app.ui.common.rememberGameLoop
import com.tqascend.sunnysillyworld.app.ui.home.HomeActivity
import com.tqascend.sunnysillyworld.app.util.Sfx
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

/** Màn chơi: chạm để bạn thú nhảy lên các bậc, mỗi bậc mới lên được +1 điểm. */
@AndroidEntryPoint
class JumpActivity : com.tqascend.sunnysillyworld.app.ui.base.BaseActivity() {
    override val guestGameKey = "jump"   // chế độ khách: chơi thử vài phút rồi phải đăng nhập
    override val requireNetwork = true   // mất mạng lúc đang chơi → dừng game + hộp thoại bật mạng
    override val nativeCollapId: Int = R.string.native_cl_jump
    @Inject lateinit var repo: com.tqascend.sunnysillyworld.app.data.ScoreRepo
    private val animal by lazy { com.tqascend.sunnysillyworld.app.model.Animals.byId(intent.getStringExtra(EXTRA_ANIMAL)) }

    @Composable
    override fun ScreenContent() {
        val best = repo.score.collectAsState(com.tqascend.sunnysillyworld.app.data.ScoreEntity()).value.bestJump
        JumpScreen(
            animal, best,
            onPoints = { repo.addAsync(it) },
            onGameOver = { repo.recordBestAsync(com.tqascend.sunnysillyworld.app.data.Game.JUMP, it) },
            onChangeAnimal = ::finish,
            onHome = {
                startActivity(Intent(this, com.tqascend.sunnysillyworld.app.ui.home.HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                finish()
            }
        )
    }

    companion object { const val EXTRA_ANIMAL = "animal" }
}

private enum class PType { NORMAL, BREAK, SPRING, MOVING }

private class Plat(val id: Int, var x: Float, val y: Float, val type: PType, var vx: Float = 0f) {
    var breakT = -1f          // >= 0: đang gãy
    var broken = false
    var fallY = 0f
    var springT = 0f
}

private class JumpState(val onPoints: (Int) -> Unit, val onOver: (Int) -> Unit) {
    var w = 0f; var h = 0f
    var score by mutableIntStateOf(0)
    var over by mutableStateOf(false)
    var started by mutableStateOf(false)
    val plats = mutableListOf<Plat>()
    var px = 0f; var py = 0f; var vx = 0f; var vy = 0f
    var on: Plat? = null
    var camTop = 0f; var time = 0f; var facing = 1f; var squash = 0f
    var moveDir = 0                 // -1 trái, 0 đứng yên, 1 phải (nút giữ)
    private var offX = 0f           // vị trí trên bậc đang đứng (so với tâm bậc)
    private var nextId = 0; private var highest = 0

    val platW get() = w * 0.24f
    val platH get() = h * 0.024f
    val gap get() = h * 0.12f
    val r get() = w * 0.065f
    private val g get() = h * 2.6f
    private val jumpV get() = sqrt(2 * g * gap * 1.75f)
    private val springV get() = sqrt(2 * g * gap * 5.5f)

    fun init(width: Float, height: Float) {
        if (w == width && h == height && plats.isNotEmpty()) return
        w = width; h = height; reset()
    }

    fun reset() {
        plats.clear(); nextId = 0; highest = 0; score = 0; over = false; started = false
        camTop = 0f
        // bậc đầu cao hơn đáy một chút để nút điều khiển ở dưới không che bạn thú
        val first = Plat(nextId++, w / 2, h * 0.6f, PType.NORMAL)
        plats += first
        px = first.x; py = first.y; vx = 0f; vy = 0f; on = first; offX = 0f; moveDir = 0
        generate()
    }

    private fun generate() {
        while (plats.last().y > camTop - h * 0.4f) {
            val last = plats.last()
            val id = nextId++
            val y = last.y - gap * (0.85f + Random.nextFloat() * 0.3f)
            val maxDx = w * 0.45f
            val x = (last.x + (Random.nextFloat() * 2 - 1) * maxDx).coerceIn(platW / 2, w - platW / 2)
            val roll = Random.nextFloat()
            // bậc gỗ dễ gãy không đứng liền nhau để luôn có đường đi
            val type = when {
                id > 4 && roll < 0.08f -> PType.SPRING
                id > 7 && roll < 0.24f && last.type != PType.BREAK -> PType.BREAK
                id > 12 && roll < 0.40f -> PType.MOVING
                else -> PType.NORMAL
            }
            val pv = if (type == PType.MOVING) w * (0.15f + Random.nextFloat() * 0.15f) * (if (Random.nextBoolean()) 1 else -1) else 0f
            plats += Plat(id, x, y, type, pv)
        }
        plats.removeAll { it.y > camTop + h + h * 0.2f && it !== on }
    }

    private val speed get() = w * 0.7f

    /** Nút Nhảy: chỉ nhảy được khi đang đứng trên bậc. */
    fun jump() {
        if (over) return
        started = true
        val cur = on ?: return
        vy = -jumpV
        vx = moveDir * speed
        on = null; squash = 0.15f
        if (cur.type == PType.MOVING) vx += cur.vx
        com.tqascend.sunnysillyworld.app.util.Sfx.play(com.tqascend.sunnysillyworld.app.util.Sfx.JUMP)
    }

    fun setMove(dir: Int) {
        moveDir = dir
        if (dir != 0) { started = true; facing = dir.toFloat() }
    }

    fun update(dt: Float) {
        if (w == 0f) return
        time += dt; squash = maxOf(0f, squash - dt)
        plats.forEach { p ->
            if (p.type == PType.MOVING) {
                p.x += p.vx * dt
                if (p.x < platW / 2 || p.x > w - platW / 2) { p.vx = -p.vx; p.x = p.x.coerceIn(platW / 2, w - platW / 2) }
            }
            if (p.breakT >= 0f) { p.breakT += dt; if (p.breakT > 0.55f && !p.broken) { p.broken = true; com.tqascend.sunnysillyworld.app.util.Sfx.play(
                com.tqascend.sunnysillyworld.app.util.Sfx.CRACK) } }
            if (p.broken) p.fallY += dt * h * 1.2f
            p.springT = maxOf(0f, p.springT - dt)
        }
        if (over) return
        val cur = on
        if (cur != null) {
            // giữ ◀ ▶ thì đi trên bậc, đi quá mép thì rơi xuống
            offX += moveDir * speed * dt
            px = cur.x + offX; py = cur.y
            if (cur.broken || abs(offX) > platW / 2 + r * 0.35f) { on = null; vy = 0f; vx = moveDir * speed }
        } else {
            val prevY = py
            vy += g * dt
            px += vx * dt; py += vy * dt
            vx += (moveDir * speed - vx) * minOf(1f, dt * 8f)   // điều khiển trên không
            if (px < -r) px += w + 2 * r
            if (px > w + r) px -= w + 2 * r
            if (vy > 0) {
                val land = plats.firstOrNull { p -> !p.broken && prevY <= p.y && py >= p.y && abs(px - p.x) <= platW / 2 + r * 0.35f }
                if (land != null) landOn(land)
            }
        }
        // camera chỉ đi lên
        val target = py - h * 0.5f
        if (target < camTop) camTop += (target - camTop) * minOf(1f, dt * 6f)
        generate()
        if (py > camTop + h + r * 2) {
            over = true; com.tqascend.sunnysillyworld.app.util.Sfx.play(
                com.tqascend.sunnysillyworld.app.util.Sfx.FAIL); onOver(score)
        }
    }

    private fun landOn(p: Plat) {
        py = p.y; vy = 0f; vx = 0f; squash = 0.2f; offX = px - p.x
        if (p.id > highest) {
            val gained = p.id - highest
            highest = p.id; score += gained; onPoints(gained)
        }
        when (p.type) {
            PType.SPRING -> { vy = -springV; p.springT = 0.3f; com.tqascend.sunnysillyworld.app.util.Sfx.play(
                com.tqascend.sunnysillyworld.app.util.Sfx.SPRING) }
            PType.BREAK -> { on = p; if (p.breakT < 0f) p.breakT = 0f; com.tqascend.sunnysillyworld.app.util.Sfx.play(
                com.tqascend.sunnysillyworld.app.util.Sfx.CRACK, 0.5f) }
            else -> { on = p; com.tqascend.sunnysillyworld.app.util.Sfx.play(
                com.tqascend.sunnysillyworld.app.util.Sfx.THUD, 0.4f) }
        }
    }
}

@Composable
private fun JumpScreen(animal: com.tqascend.sunnysillyworld.app.model.Animal, best: Int, onPoints: (Int) -> Unit, onGameOver: (Int) -> Unit, onChangeAnimal: () -> Unit, onHome: () -> Unit) {
    val st = remember { JumpState(onPoints, onGameOver) }
    LaunchedEffect(st.score) { if (st.score > best) onGameOver(st.score) }
    val frame = com.tqascend.sunnysillyworld.app.ui.common.rememberGameLoop(st) {
        st.update(it)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // màn nhỏ: nút nhỏ lại; tablet: nút to hơn cho dễ bấm
        val btn = when { maxWidth < 360.dp || maxHeight < 560.dp -> 68.dp; maxWidth >= 600.dp -> 100.dp; else -> 84.dp }
        Canvas(Modifier.fillMaxSize()) {
            frame.longValue
            // vùng chơi tối đa rộng 0.7 x chiều cao (tablet / màn ngang), nằm giữa màn
            val fieldW = minOf(size.width, size.height * 0.7f)
            st.init(fieldW, size.height)
            drawJump(st, animal, (size.width - fieldW) / 2)
        }
        Row(Modifier.fillMaxWidth().safeDrawingPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            com.tqascend.sunnysillyworld.app.ui.common.BackButton(onChangeAnimal)
            Spacer(Modifier.weight(1f))
            com.tqascend.sunnysillyworld.app.ui.common.Pill("🏆 ${stringResource(R.string.best_score, maxOf(best, st.score))}", color = Color(0xFF6D4C41), modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(10.dp))
            com.tqascend.sunnysillyworld.app.ui.common.Pill(
                "${animal.emoji} ${
                    stringResource(
                        R.string.score,
                        st.score
                    )
                }", color = Color(0xFF2E7D32)
            )
        }
        if (!st.started) {
            Text(stringResource(R.string.jump_tap), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1B5E20),
                modifier = Modifier.align(Alignment.Center).widthIn(max = 480.dp).padding(horizontal = 24.dp), textAlign = TextAlign.Center)
        }
        // nút điều khiển: giữ ◀ ▶ để di chuyển, bấm Nhảy để nhảy lên
        Row(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            com.tqascend.sunnysillyworld.app.ui.common.HoldButton(
                "◀",
                Color(0xFF42A5F5),
                btn,
                onHold = { st.setMove(if (it) -1 else if (st.moveDir == -1) 0 else st.moveDir) })
            Spacer(Modifier.width(14.dp))
            com.tqascend.sunnysillyworld.app.ui.common.HoldButton(
                "▶",
                Color(0xFF42A5F5),
                btn,
                onHold = { st.setMove(if (it) 1 else if (st.moveDir == 1) 0 else st.moveDir) })
            Spacer(Modifier.weight(1f))
            com.tqascend.sunnysillyworld.app.ui.common.HoldButton(
                "⬆",
                Color(0xFF43A047),
                btn * 1.24f,
                label = stringResource(R.string.jump),
                onHold = { if (it) st.jump() })
        }
        if (st.over) {
            com.tqascend.sunnysillyworld.app.ui.common.ResultOverlay(
                animal.emoji,
                stringResource(R.string.jump_fall),
                stringResource(R.string.your_score, st.score)
            ) {
                com.tqascend.sunnysillyworld.app.ui.common.BigButton(
                    stringResource(R.string.play_again),
                    { st.reset() },
                    Modifier.fillMaxWidth(),
                    color = Color(0xFF43A047)
                )
                com.tqascend.sunnysillyworld.app.ui.common.ResultButtons(
                    Triple(
                        stringResource(R.string.change_animal),
                        Color(0xFFFFA000),
                        onChangeAnimal
                    ),
                    Triple(stringResource(R.string.home), Color(0xFF78909C), onHome)
                )
            }
        }
    }
}

private fun DrawScope.drawJump(st: JumpState, animal: com.tqascend.sunnysillyworld.app.model.Animal, ox: Float) {
    val h = size.height
    // trời chuyển màu dần khi lên cao (nền trải hết màn)
    val k = (-st.camTop / (h * 40f)).coerceIn(0f, 1f)
    val top = lerpColor(Color(0xFF4FC3F7), Color(0xFF283593), k)
    drawRect(Brush.verticalGradient(listOf(top, Color(0xFFE1F5FE))))
    // mây trôi chậm hơn (parallax)
    val cw = st.w
    for (i in 0 until 6) {
        val period = h * 1.6f
        val cy = ((i * period / 6f - st.camTop * 0.3f) % period + period) % period - h * 0.3f
        val cx = (i * 0.37f % 1f) * size.width
        drawCircle(Color.White.copy(alpha = 0.7f), cw * 0.06f, Offset(cx, cy))
        drawCircle(Color.White.copy(alpha = 0.7f), cw * 0.08f, Offset(cx + cw * 0.07f, cy - cw * 0.02f))
        drawCircle(Color.White.copy(alpha = 0.7f), cw * 0.06f, Offset(cx + cw * 0.14f, cy))
    }
    if (ox > 0f) {
        // màn rộng: tô nhạt 2 bên để thấy rõ biên vùng chơi
        drawRect(Color.Black.copy(alpha = 0.08f), Offset.Zero, Size(ox, h))
        drawRect(Color.Black.copy(alpha = 0.08f), Offset(ox + st.w, 0f), Size(size.width - ox - st.w, h))
    }
    clipRect(ox, 0f, ox + st.w, h) { translate(left = ox) { drawJumpField(st, animal) } }
}

private fun DrawScope.drawJumpField(st: JumpState, animal: com.tqascend.sunnysillyworld.app.model.Animal) {
    val h = size.height
    val pw = st.platW; val ph = st.platH
    st.plats.forEach { p ->
        val y = p.y - st.camTop + p.fallY
        if (y < -50 || y > h + 50) return@forEach
        val left = p.x - pw / 2
        when (p.type) {
            PType.NORMAL, PType.SPRING -> {
                drawRoundRect(Color(0xFF8D6E63), Offset(left, y), Size(pw, ph * 1.3f), CornerRadius(ph * 0.6f))
                drawRoundRect(Color(0xFF7CB342), Offset(left - 4f, y - ph * 0.15f), Size(pw + 8f, ph * 0.7f), CornerRadius(ph * 0.4f))
                for (i in 0 until 5) drawCircle(Color(0xFF9CCC65), ph * 0.18f, Offset(left + pw * (0.1f + i * 0.2f), y + ph * 0.05f))
                if (p.type == PType.SPRING) {
                    val sh = ph * (if (p.springT > 0f) 2.6f else 1.6f)
                    val sx = p.x + pw * 0.2f
                    val path = Path().apply {
                        moveTo(sx - ph * 0.5f, y - ph * 0.1f)
                        for (i in 1..5) lineTo(sx + (if (i % 2 == 0) -ph * 0.5f else ph * 0.5f), y - ph * 0.1f - sh * i / 5f)
                    }
                    drawPath(path, Color(0xFF78909C), style = Stroke(5f))
                    drawRoundRect(Color(0xFFE53935), Offset(sx - ph * 0.8f, y - ph * 0.3f - sh), Size(ph * 1.6f, ph * 0.5f), CornerRadius(6f))
                }
            }
            PType.BREAK -> {
                val split = if (p.broken) p.fallY * 0.3f else 0f
                val ang = if (p.broken) minOf(40f, p.fallY * 0.2f) else if (p.breakT >= 0f) kotlin.math.sin(p.breakT * 60f) * 3f else 0f
                rotate(-ang, Offset(p.x - split, y)) {
                    drawRoundRect(Color(0xFFA1887F), Offset(left - split, y), Size(pw / 2 - 2f, ph * 1.2f), CornerRadius(ph * 0.3f))
                }
                rotate(ang, Offset(p.x + split, y)) {
                    drawRoundRect(Color(0xFFA1887F), Offset(p.x + 2f + split, y), Size(pw / 2 - 2f, ph * 1.2f), CornerRadius(ph * 0.3f))
                }
                drawLine(Color(0xFF5D4037), Offset(left + pw * 0.15f - split, y + ph * 0.6f), Offset(left + pw * 0.4f - split, y + ph * 0.6f), 3f)
                drawLine(Color(0xFF5D4037), Offset(left + pw * 0.6f + split, y + ph * 0.5f), Offset(left + pw * 0.85f + split, y + ph * 0.5f), 3f)
            }
            PType.MOVING -> {
                drawRoundRect(Color(0xFF4FC3F7), Offset(left, y), Size(pw, ph * 1.2f), CornerRadius(ph * 0.6f))
                drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(left + 6f, y + 3f), Size(pw - 12f, ph * 0.35f), CornerRadius(ph * 0.2f))
                drawEmoji(if (p.vx > 0) "▶" else "◀", p.x, y + ph * 0.6f, ph * 0.9f, 0.7f)
            }
        }
    }
    // bạn thú: co giãn khi bật nhảy / tiếp đất, quay mặt theo hướng nhảy
    val r = st.r
    val ax = st.px; val ay = st.py - st.camTop - r * 0.95f
    val stretch = when {
        st.squash > 0f && st.on != null -> 1f - st.squash
        st.vy < 0 -> 1.12f
        else -> 1f
    }
    scale(st.facing * (2f - stretch), stretch, Offset(ax, ay + r)) { drawEmoji(animal.emoji, ax, ay, r * 2.1f) }
}

private fun lerpColor(a: Color, b: Color, t: Float) = Color(
    a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f
)
