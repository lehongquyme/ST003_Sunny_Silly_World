package com.tqascend.sunnysillyworld.app.ui.prank

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import com.tqascend.sunnysillyworld.app.util.Analytics
import com.tqascend.sunnysillyworld.app.util.PermissionHelper
import com.tqascend.sunnysillyworld.app.util.checkPermissions
import com.tqascend.sunnysillyworld.app.util.declared
import com.tqascend.sunnysillyworld.app.util.pickImageIntent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.model.Animal
import com.tqascend.sunnysillyworld.app.model.Animals
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.common.AppBarShell
import com.tqascend.sunnysillyworld.app.ui.common.AppBarTitle
import com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText
import com.tqascend.sunnysillyworld.app.ui.common.BackButton
import com.tqascend.sunnysillyworld.app.ui.common.drawEmoji
import com.tqascend.sunnysillyworld.app.ui.common.drawLabel
import com.tqascend.sunnysillyworld.app.ui.common.rememberGameLoop
import com.tqascend.sunnysillyworld.app.util.Sfx
import com.tqascend.sunnysillyworld.app.util.Str
import com.tqascend.sunnysillyworld.app.util.loadSquareImage
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

@AndroidEntryPoint
class PrankActivity : com.tqascend.sunnysillyworld.app.ui.base.BaseActivity() {
    override val guestGameKey = "prank"   // chế độ khách: chơi thử vài phút rồi phải đăng nhập
    override val nativeCollapId: Int = R.string.native_cl_prank
    @Composable
    override fun ScreenContent() = PrankScreen(onBack = ::finish)
}

/** Người đang ngủ: 1 bạn thú (emoji) hoặc ảnh chọn từ máy. */
sealed interface Sleeper {
    data class Pet(val animal: com.tqascend.sunnysillyworld.app.model.Animal) : Sleeper
    class Photo(val img: ImageBitmap) : Sleeper
}

@Composable
fun PrankScreen(onBack: () -> Unit) {
    var sleeper by remember { mutableStateOf<Sleeper?>(null) }
    BackHandler(sleeper != null) { sleeper = null }
    val s = sleeper
    if (s == null) PickSleeper(onBack) { sleeper = it }
    else PrankGame(s) { sleeper = null }
}

// ── Chọn nhân vật ──────────────────────────────────────────────────────────
@Composable
private fun PickSleeper(onBack: () -> Unit, onPick: (Sleeper) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    // giống AnimalMaker: chọn ảnh bằng ACTION_PICK; Android 12 trở xuống xin quyền bộ nhớ trước
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data
        if (res.resultCode == android.app.Activity.RESULT_OK && uri != null) {
            com.tqascend.sunnysillyworld.app.util.Analytics.log("prank_pick_photo_done")
            scope.launch { com.tqascend.sunnysillyworld.app.util.loadSquareImage(
                ctx,
                uri
            )?.let { onPick(Sleeper.Photo(it)) } }
        }
    }
    var denied by remember { mutableIntStateOf(0) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        // ACTION_PICK tự cấp quyền đọc ảnh được chọn, nên vẫn mở trình chọn ảnh dù quyền bị từ chối
        if (!(res.isNotEmpty() && res.values.all { it })) denied++
        picker.launch(com.tqascend.sunnysillyworld.app.util.pickImageIntent())
    }
    fun pickPhoto() {
        com.tqascend.sunnysillyworld.app.util.Analytics.log("prank_pick_photo")
        when {
            !com.tqascend.sunnysillyworld.app.util.PermissionHelper.needsStorageForPick || ctx.checkPermissions(
                com.tqascend.sunnysillyworld.app.util.PermissionHelper.storagePermission) -> picker.launch(
                com.tqascend.sunnysillyworld.app.util.pickImageIntent()
            )
            denied >= 1 -> picker.launch(com.tqascend.sunnysillyworld.app.util.pickImageIntent())
            else -> permLauncher.launch(ctx.declared(com.tqascend.sunnysillyworld.app.util.PermissionHelper.storagePermission))
        }
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF311B92), Color(0xFF7E57C2)))).safeDrawingPadding().padding(horizontal = 12.dp),
        contentAlignment = Alignment.TopCenter
    ) {
      val cols = when { maxWidth >= 840.dp -> 6; maxWidth >= 600.dp -> 5; else -> 3 }
      Column(Modifier.widthIn(max = 960.dp).fillMaxSize()) {
        com.tqascend.sunnysillyworld.app.ui.common.AppBarShell(
            left = {
                com.tqascend.sunnysillyworld.app.ui.common.BackButton(
                    onBack
                )
            },
            center = {
                com.tqascend.sunnysillyworld.app.ui.common.AppBarTitle(
                    stringResource(R.string.t_prank),
                    Color.White
                )
            })
          com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
              stringResource(R.string.pick_character),
              Modifier.fillMaxWidth().padding(bottom = 12.dp),
              color = Color.White,
              fontSize = 18.sp,
              minFontSize = 12.sp,
              maxLines = 2,
              fontWeight = FontWeight.Bold,
              textAlign = TextAlign.Center
          )
        LazyVerticalGrid(
            GridCells.Fixed(cols), Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.fillMaxWidth().height(72.dp).shadow(4.dp, RoundedCornerShape(20.dp))
                        .background(Color(0xFFFFCA28), RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp))
                        .clickable { pickPhoto() }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
                ) {
                    Text("📷", fontSize = 32.sp)
                    Spacer(Modifier.width(10.dp))
                    com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                        stringResource(R.string.pick_photo),
                        fontSize = 18.sp,
                        minFontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF4E342E)
                    )
                }
            }
            items(com.tqascend.sunnysillyworld.app.model.Animals.all, key = { it.id }) { a ->
                Column(
                    Modifier.aspectRatio(1f).shadow(4.dp, RoundedCornerShape(20.dp)).background(Color.White, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp)).clickable { com.tqascend.sunnysillyworld.app.util.Analytics.log("prank_pick_${a.id}", a.id); onPick(Sleeper.Pet(a)) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                ) {
                    Text(a.emoji, fontSize = 42.sp)
                    com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                        stringResource(a.nameRes),
                        Modifier.padding(horizontal = 4.dp),
                        fontSize = 14.sp,
                        minFontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF4E342E),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
      }
    }
}

// ── Game ────────────────────────────────────────────────────────────────────
private enum class Mode { THROW, DROP, SHOOT }

private class PrankItem(val id: String, val icon: String, val projectile: String, val mode: Mode, val power: Float, val sound: String, val splat: Color?)

private val prankItems = listOf(
    PrankItem("shoe", "👟", "👟", Mode.THROW, 0.15f, com.tqascend.sunnysillyworld.app.util.Sfx.THUD, null),
    PrankItem("tomato", "🍅", "🍅", Mode.THROW, 0.12f, com.tqascend.sunnysillyworld.app.util.Sfx.SPLAT, Color(0xFFE53935)),
    PrankItem("teddy", "🧸", "🧸", Mode.THROW, 0.08f, com.tqascend.sunnysillyworld.app.util.Sfx.THUD, null),
    PrankItem("ball", "🏀", "🏀", Mode.THROW, 0.18f, com.tqascend.sunnysillyworld.app.util.Sfx.THUD, null),
    PrankItem("water", "💦", "💦", Mode.DROP, 0.25f, com.tqascend.sunnysillyworld.app.util.Sfx.SPLAT, Color(0xFF42A5F5)),
    PrankItem("balloon", "🎈", "🎈", Mode.DROP, 0.2f, com.tqascend.sunnysillyworld.app.util.Sfx.POP, Color(0xFF64B5F6)),
    PrankItem("egg", "🥚", "🥚", Mode.DROP, 0.15f, com.tqascend.sunnysillyworld.app.util.Sfx.SPLAT, Color(0xFFFFEE58)),
    PrankItem("water_gun", "🔫", "💧", Mode.SHOOT, 0.1f, com.tqascend.sunnysillyworld.app.util.Sfx.SPLAT, Color(0xFF29B6F6)),
    PrankItem("party_popper", "🎉", "🎊", Mode.SHOOT, 0.12f, com.tqascend.sunnysillyworld.app.util.Sfx.POP, null)
)

private enum class Phase { BUBBLE, STARTLED, SLEEP, SCREAM }

private class Shot(val item: PrankItem, val sx: Float, val sy: Float, val ex: Float, val ey: Float, val dur: Float) {
    var t = 0f
    val spin = Random.nextFloat() * 720f - 360f
}

private class Fx(
    val x: Float, val y: Float, val life: Float, val emoji: String? = null, val color: Color? = null,
    val vx: Float = 0f, val vy: Float = 0f, val size: Float = 1f
) { var t = 0f }

private class PrankState {
    var w = 1f; var h = 1f
    var phase by mutableStateOf(Phase.BUBBLE)
    var anger by mutableFloatStateOf(0f)
    var phaseT = 0f; var time = 0f; var shake = 0f; var twitch = 0f
    val shots = mutableListOf<Shot>()
    val fx = mutableListOf<Fx>()

    // Hình học (theo kích thước Canvas)
    val bedTop get() = h * 0.60f
    val headR get() = minOf(w * 0.12f, h * 0.075f)
    val headX get() = w * 0.25f
    val headY get() = bedTop - headR * 0.55f
    val bubbleX get() = headX + headR * 1.25f
    val bubbleY get() = headY - headR * 0.1f

    fun launch(item: PrankItem) {
        if (shots.size >= 6) return
        val ex = w * (0.22f + Random.nextFloat() * 0.6f)
        val ey = bedTop - headR * (Random.nextFloat() * 0.8f)
        com.tqascend.sunnysillyworld.app.util.Sfx.play(com.tqascend.sunnysillyworld.app.util.Sfx.WHOOSH, 0.6f)
        shots += when (item.mode) {
            Mode.THROW -> Shot(item, w * (0.3f + Random.nextFloat() * 0.4f), h + 60f, ex, ey, 0.75f)
            Mode.DROP -> Shot(item, ex, -80f, ex, ey, 0.6f)
            Mode.SHOOT -> {
                fx += Fx(w - headR * 0.8f, ey - headR * 0.6f, 0.5f, emoji = item.icon, size = 1.3f)
                Shot(item, w - headR * 1.4f, ey - headR * 0.6f, ex, ey, 0.32f)
            }
        }
    }

    fun update(dt: Float) {
        time += dt; phaseT += dt
        shake = maxOf(0f, shake - dt)
        twitch = maxOf(0f, twitch - dt)
        when (phase) {
            Phase.STARTLED -> if (phaseT > 2.8f) enter(Phase.SLEEP)
            Phase.SCREAM -> if (phaseT > 3f) { enter(Phase.SLEEP); anger = 0f }
            else -> Unit
        }
        val it = shots.iterator()
        while (it.hasNext()) {
            val s = it.next()
            s.t += dt / s.dur
            if (s.t >= 1f) { it.remove(); hit(s) }
        }
        fx.forEach { f -> f.t += dt }
        fx.removeAll { it.t >= it.life }
    }

    private fun enter(p: Phase) { phase = p; phaseT = 0f }

    private fun hit(s: Shot) {
        com.tqascend.sunnysillyworld.app.util.Sfx.play(s.item.sound)
        shake = 0.25f
        if (s.item.splat != null) {
            fx += Fx(s.ex, s.ey, 2.5f, color = s.item.splat, size = 1f)
            repeat(6) { fx += Fx(s.ex, s.ey, 0.6f, color = s.item.splat, vx = (Random.nextFloat() - 0.5f) * 600f, vy = -Random.nextFloat() * 500f, size = 0.25f) }
        } else fx += Fx(s.ex, s.ey, 0.45f, emoji = "💥", size = 1.2f)
        when (phase) {
            Phase.BUBBLE -> {
                // lần đầu: vỡ bong bóng, giật mình
                com.tqascend.sunnysillyworld.app.util.Sfx.play(com.tqascend.sunnysillyworld.app.util.Sfx.POP); com.tqascend.sunnysillyworld.app.util.Sfx.play(
                    com.tqascend.sunnysillyworld.app.util.Sfx.STARTLE)
                repeat(10) { i ->
                    val a = i / 10f * 2 * PI.toFloat()
                    fx += Fx(bubbleX, bubbleY, 0.5f, color = Color(0xCCB3E5FC), vx = cos(a) * 400f, vy = sin(a) * 400f, size = 0.2f)
                }
                fx += Fx(bubbleX, bubbleY, 0.6f, emoji = "💥", size = 1.4f)
                enter(Phase.STARTLED)
            }
            Phase.SLEEP -> {
                anger = (anger + s.item.power).coerceAtMost(1f)
                twitch = 0.35f
                if (anger >= 1f) { enter(Phase.SCREAM); com.tqascend.sunnysillyworld.app.util.Sfx.play(
                    com.tqascend.sunnysillyworld.app.util.Sfx.SCREAM) }
                else fx += Fx(headX, headY - headR * 1.4f, 0.7f, emoji = "💢", size = 0.6f)
            }
            else -> Unit
        }
    }
}

@Composable
private fun PrankGame(sleeper: Sleeper, onExit: () -> Unit) {
    val st = remember(sleeper) { PrankState() }
    val frame = com.tqascend.sunnysillyworld.app.ui.common.rememberGameLoop(st) {
        st.update(it)
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            frame.longValue
            st.w = size.width; st.h = size.height
            val sx = if (st.shake > 0) sin(st.time * 90f) * 10f * st.shake / 0.25f else 0f
            translate(left = sx) { drawRoom(st); drawBed(st, sleeper); drawShotsAndFx(st) }
        }
        // thanh trên: back, tên, thanh bực mình màu đỏ
        Column(Modifier.align(Alignment.TopCenter).safeDrawingPadding().widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 12.dp)) {
            com.tqascend.sunnysillyworld.app.ui.common.AppBarShell(
                left = {
                    com.tqascend.sunnysillyworld.app.ui.common.BackButton(
                        onExit
                    )
                },
                center = {
                    com.tqascend.sunnysillyworld.app.ui.common.AppBarTitle(
                        stringResource(R.string.t_prank),
                        Color.White
                    )
                })
            AngerBar(st.anger, st.phase == Phase.SCREAM)
        }
        // khay đồ vật để ném / thả / bắn
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().safeDrawingPadding().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                stringResource(R.string.prank_hint),
                Modifier.padding(horizontal = 16.dp),
                color = Color.White,
                fontSize = 14.sp,
                minFontSize = 10.sp,
                maxLines = 2,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            // khay đồ: căn giữa khi màn rộng (tablet), cuộn ngang khi màn hẹp
            LazyRow(contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                items(prankItems) { item ->
                    Box(
                        Modifier.size(64.dp).shadow(4.dp, CircleShape).background(Color.White, CircleShape).clip(CircleShape)
                            .clickable { com.tqascend.sunnysillyworld.app.util.Analytics.log("prank_item_${item.id}", item.id); st.launch(item) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(item.icon, fontSize = 32.sp)
                        Text(
                            when (item.mode) { Mode.THROW -> "↗"; Mode.DROP -> "↓"; Mode.SHOOT -> "→" },
                            fontSize = 11.sp, color = Color(0xFF7E57C2), fontWeight = FontWeight.Bold,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AngerBar(anger: Float, screaming: Boolean) {
    Row(
        Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.25f), RoundedCornerShape(16.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(if (screaming) "😡" else "😤", fontSize = 22.sp)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.anger), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1,
            modifier = Modifier.widthIn(max = 120.dp), overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.85f))) {
            Box(
                Modifier.fillMaxHeight().fillMaxWidth(anger.coerceIn(0f, 1f))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFF8A80), Color(0xFFD50000))), RoundedCornerShape(9.dp))
            )
        }
    }
}

// ── Vẽ ──────────────────────────────────────────────────────────────────────
private fun DrawScope.drawRoom(st: PrankState) {
    val w = size.width; val h = size.height
    drawRect(Brush.verticalGradient(listOf(Color(0xFF283593), Color(0xFF5C6BC0)), endY = h * 0.72f))
    // cửa sổ có trăng sao
    val win = Rect(w * 0.6f, h * 0.24f, w * 0.9f, h * 0.42f)
    drawRoundRect(Color(0xFF1A237E), win.topLeft, win.size, CornerRadius(16f))
    drawCircle(Color(0xFFFFF59D), win.width * 0.13f, Offset(win.left + win.width * 0.7f, win.top + win.height * 0.35f))
    drawEmoji("✨", win.left + win.width * 0.25f, win.top + win.height * 0.3f, win.height * 0.2f, 0.6f + 0.4f * sin(st.time * 3f))
    drawRoundRect(Color(0xFFBCAAA4), win.topLeft, win.size, CornerRadius(16f), style = Stroke(10f))
    drawLine(Color(0xFFBCAAA4), Offset(win.center.x, win.top), Offset(win.center.x, win.bottom), 6f)
    // sàn gỗ
    drawRect(Color(0xFF8D6E63), Offset(0f, h * 0.72f), Size(w, h * 0.28f))
    var x = 0f
    while (x < w) { drawLine(Color(0xFF6D4C41), Offset(x, h * 0.72f), Offset(x - 40f, h), 3f); x += w / 7f }
}

private fun DrawScope.drawBed(st: PrankState, sleeper: Sleeper) {
    val w = size.width
    val top = st.bedTop
    val r = st.headR
    val wood = Color(0xFF6D4C41)
    // đầu giường, cuối giường, chân giường
    drawRoundRect(wood, Offset(w * 0.06f, top - r * 2.4f), Size(w * 0.06f, r * 4.6f), CornerRadius(18f))
    drawRoundRect(wood, Offset(w * 0.88f, top - r * 0.8f), Size(w * 0.05f, r * 3f), CornerRadius(14f))
    drawRect(Color(0xFF5D4037), Offset(w * 0.1f, top + r * 0.6f), Size(w * 0.8f, r * 0.9f))
    drawRect(wood, Offset(w * 0.12f, top + r * 1.5f), Size(w * 0.04f, r * 0.7f))
    drawRect(wood, Offset(w * 0.84f, top + r * 1.5f), Size(w * 0.04f, r * 0.7f))
    // nệm
    drawRoundRect(Color.White, Offset(w * 0.11f, top - r * 0.1f), Size(w * 0.78f, r * 0.8f), CornerRadius(20f))
    // gối
    drawOval(Color(0xFFE1F5FE), Offset(w * 0.12f, top - r * 0.75f), Size(r * 2.6f, r * 1.0f))

    // đầu nhân vật
    val breath = sin(st.time * 2.2f)
    var hx = st.headX; var hy = st.headY; var flip = 1f; var tilt = -14f; var scale = 1f
    when (st.phase) {
        Phase.STARTLED -> {
            tilt = 0f
            hy -= abs(sin(st.phaseT * 10f)) * r * 0.25f * maxOf(0f, 1f - st.phaseT / 1.5f) + r * 0.15f
            flip = if ((st.phaseT / 0.28f).toInt() % 2 == 0) 1f else -1f   // lật trái lật phải
        }
        Phase.SCREAM -> { tilt = 0f; hx += sin(st.time * 70f) * r * 0.08f; hy -= r * 0.35f; scale = 1.15f }
        else -> { if (st.twitch > 0) hx += sin(st.time * 80f) * r * 0.06f }
    }
    rotate(tilt, Offset(hx, hy)) {
        scale(flip * scale, scale, Offset(hx, hy)) {
            drawSleeperHead(sleeper, hx, hy, r)
            if (st.phase == Phase.BUBBLE || st.phase == Phase.SLEEP) drawNightcap(hx, hy, r)
        }
    }

    // chăn (phồng lên xẹp xuống theo nhịp thở)
    val bump = r * (0.9f + 0.08f * breath)
    val blanket = Path().apply {
        moveTo(w * 0.33f, top + r * 0.6f)
        lineTo(w * 0.33f, top - r * 0.3f)
        cubicTo(w * 0.42f, top - bump * 1.2f, w * 0.62f, top - bump * 1.2f, w * 0.72f, top - r * 0.5f)
        quadraticTo(w * 0.82f, top - r * 0.6f, w * 0.88f, top - r * 0.1f)
        lineTo(w * 0.88f, top + r * 0.6f)
        close()
    }
    drawPath(blanket, Brush.verticalGradient(listOf(Color(0xFFFF8A65), Color(0xFFE64A19)), startY = top - bump, endY = top + r))
    drawLine(Color(0xFFFFCCBC), Offset(w * 0.33f, top - r * 0.1f), Offset(w * 0.33f, top + r * 0.6f), 10f)

    // bong bóng ngủ zzz / biểu cảm
    when (st.phase) {
        Phase.BUBBLE -> {
            val br = r * (0.55f + 0.18f * (0.5f + 0.5f * sin(st.time * 1.6f)))
            val c = Offset(st.bubbleX + br * 0.5f, st.bubbleY)
            drawCircle(Color(0x6690CAF9), br, c)
            drawCircle(Color(0xCCFFFFFF), br, c, style = Stroke(3f))
            drawCircle(Color(0xDDFFFFFF), br * 0.18f, Offset(c.x - br * 0.4f, c.y - br * 0.4f))
            drawLabel("Zzz", c.x, c.y, br * 0.55f, Color(0xFF1565C0), stroke = null)
        }
        Phase.SLEEP -> {
            val zt = (st.time % 2f) / 2f
            drawLabel("z", hx + r * (0.9f + zt * 0.6f), hy - r * (0.6f + zt * 1.2f), r * 0.35f, Color.White, 1f - zt, stroke = null)
        }
        Phase.STARTLED -> {
            drawEmoji("❗", hx, hy - r * 1.6f, r * 0.9f)
            if (st.phaseT > 0.8f) drawEmoji("❓", hx + r * 0.9f, hy - r * 1.4f, r * 0.6f, minOf(1f, st.phaseT - 0.8f))
        }
        Phase.SCREAM -> {
            drawEmoji("💢", hx - r * 0.9f, hy - r * 1.2f, r * 0.7f)
            val bx = minOf(size.width - r * 2.2f, hx + r * 3.2f); val by = hy - r * 2.2f
            val path = Path().apply { moveTo(hx + r * 0.8f, hy - r * 0.6f); lineTo(bx - r * 0.6f, by + r * 0.4f); lineTo(bx - r * 1.4f, by + r * 0.2f); close() }
            drawPath(path, Color.White)
            drawRoundRect(Color.White, Offset(bx - r * 2f, by - r * 0.75f), Size(r * 4f, r * 1.5f), CornerRadius(r * 0.75f))
            val pulse = 1f + 0.08f * sin(st.time * 30f)
            drawLabel(com.tqascend.sunnysillyworld.app.util.Str.get(R.string.scream), bx, by, r * 0.6f * pulse, Color(0xFFD50000), stroke = null)
        }
    }
}

/** Mũ ngủ: cho biết nhân vật đang ngủ (emoji không nhắm mắt được). */
private fun DrawScope.drawNightcap(x: Float, y: Float, r: Float) {
    val cap = Path().apply {
        moveTo(x - r * 0.85f, y - r * 0.55f)
        quadraticTo(x - r * 0.1f, y - r * 1.9f, x + r * 1.15f, y - r * 1.25f)
        quadraticTo(x + r * 0.4f, y - r * 1.0f, x + r * 0.8f, y - r * 0.6f)
        close()
    }
    drawPath(cap, Color(0xFF42A5F5))
    drawRoundRect(Color.White, Offset(x - r * 0.95f, y - r * 0.72f), Size(r * 1.9f, r * 0.3f), CornerRadius(r * 0.15f))
    drawCircle(Color.White, r * 0.2f, Offset(x + r * 1.15f, y - r * 1.25f))
}

private fun DrawScope.drawSleeperHead(sleeper: Sleeper, x: Float, y: Float, r: Float) {
    when (sleeper) {
        is Sleeper.Pet -> drawEmoji(sleeper.animal.emoji, x, y, r * 2.1f)
        is Sleeper.Photo -> {
            val circle = Path().apply { addOval(Rect(Offset(x, y), r)) }
            clipPath(circle) {
                drawImage(
                    sleeper.img, srcOffset = IntOffset.Zero, srcSize = IntSize(sleeper.img.width, sleeper.img.height),
                    dstOffset = IntOffset((x - r).toInt(), (y - r).toInt()), dstSize = IntSize((2 * r).toInt(), (2 * r).toInt())
                )
            }
            drawCircle(Color.White, r, Offset(x, y), style = Stroke(6f))
        }
    }
}

private fun DrawScope.drawShotsAndFx(st: PrankState) {
    val r = st.headR
    // vết bẩn dính trên giường (vẽ trước), hạt văng và emoji (vẽ sau)
    st.fx.filter { it.color != null && it.vx == 0f && it.vy == 0f }.forEach { f ->
        val a = 1f - (f.t / f.life)
        drawCircle(f.color!!.copy(alpha = 0.85f * a), r * 0.45f, Offset(f.x, f.y))
        drawCircle(f.color.copy(alpha = 0.85f * a), r * 0.2f, Offset(f.x + r * 0.45f, f.y + r * 0.15f))
        drawCircle(f.color.copy(alpha = 0.85f * a), r * 0.16f, Offset(f.x - r * 0.4f, f.y + r * 0.25f))
    }
    st.shots.forEach { s ->
        val t = s.t.coerceIn(0f, 1f)
        val (x, y) = when (s.item.mode) {
            Mode.THROW -> Pair(s.sx + (s.ex - s.sx) * t, s.sy + (s.ey - s.sy) * t - sin(PI.toFloat() * t) * st.h * 0.35f)
            Mode.DROP -> Pair(s.ex, s.sy + (s.ey - s.sy) * t * t)
            Mode.SHOOT -> Pair(s.sx + (s.ex - s.sx) * t, s.sy + (s.ey - s.sy) * t)
        }
        rotate(if (s.item.mode == Mode.THROW) s.spin * t else 0f, Offset(x, y)) { drawEmoji(s.item.projectile, x, y, r * 1.1f) }
    }
    st.fx.forEach { f ->
        val p = f.t / f.life
        when {
            f.emoji != null -> drawEmoji(f.emoji, f.x, f.y - p * r * 0.5f, r * 1.2f * f.size * (1f + p * 0.3f), 1f - p * p)
            f.vx != 0f || f.vy != 0f -> drawCircle(
                f.color!!.copy(alpha = 1f - p), r * f.size,
                Offset(f.x + f.vx * f.t, f.y + f.vy * f.t + 900f * f.t * f.t)
            )
        }
    }
}
