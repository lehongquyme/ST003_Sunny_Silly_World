package com.tqascend.sunnysillyworld.app.ui.common

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit

val AppOrange = Color(0xFFFF8A3D)
val AppGreen = Color(0xFF4CAF50)
val AppBg = Color(0xFFFFF6E5)
val AppBarTitleColor = Color(0xFF4E342E)

@Composable
fun FunTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(primary = AppOrange, secondary = AppGreen, background = AppBg, surface = Color.White),
        content = content
    )
}

/**
 * Text tự thu nhỏ cỡ chữ (tới [minFontSize]) cho vừa chỗ, không bị cắt chữ trên màn nhỏ /
 * ngôn ngữ dài / cỡ chữ hệ thống lớn. Hết cỡ mà vẫn không vừa thì mới "…".
 */
@Composable
fun AutoSizeText(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit,
    minFontSize: TextUnit = 10.sp,
    maxLines: Int = 1,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    style: TextStyle = LocalTextStyle.current
) {
    var size by remember(text, fontSize) { mutableStateOf(fontSize) }
    var ready by remember(text, fontSize) { mutableStateOf(false) }
    Text(
        text, modifier.drawWithContent { if (ready) drawContent() },
        color = color, fontSize = size, fontWeight = fontWeight, textAlign = textAlign,
        maxLines = maxLines, softWrap = maxLines > 1, overflow = TextOverflow.Ellipsis, style = style,
        lineHeight = (size.value * 1.15f).sp,
        onTextLayout = { r ->
            if (r.hasVisualOverflow && size.value > minFontSize.value) size = (size.value * 0.9f).coerceAtLeast(minFontSize.value).sp
            else ready = true
        }
    )
}

/** Khung action bar chung: trái - giữa - phải, cao 56dp (giống ST002). Tiêu đề luôn nằm giữa 2 nút, không đè lên nút. */
@Composable
fun AppBarShell(
    modifier: Modifier = Modifier,
    left: @Composable RowScope.() -> Unit = {},
    center: @Composable () -> Unit = {},
    right: @Composable RowScope.() -> Unit = {}
) {
    Box(modifier.fillMaxWidth().padding(vertical = 8.dp).height(56.dp)) {
        Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = left)
        // chừa chỗ cho nút 2 bên (44dp + khoảng cách) để tiêu đề dài không chui xuống dưới nút
        Box(Modifier.fillMaxWidth().padding(horizontal = 52.dp).align(Alignment.Center), contentAlignment = Alignment.Center) { center() }
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), content = right)
    }
}

@Composable
fun AppBarButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, description, tint = Color.Black) }
}

@Composable
fun AppBarTitle(text: String, color: Color = AppBarTitleColor) {
    AutoSizeText(text, fontSize = 22.sp, minFontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = color, textAlign = TextAlign.Center)
}

@Composable
fun BackButton(onBack: () -> Unit) = AppBarButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", onBack)

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = AppOrange, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(26.dp), colors = ButtonDefaults.buttonColors(containerColor = color),
        contentPadding = PaddingValues(horizontal = 16.dp)
    ) { AutoSizeText(text, fontSize = 17.sp, minFontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

/** Nhãn điểm/thời gian dạng viên thuốc trắng. */
@Composable
fun Pill(text: String, color: Color = Color(0xFFE65100), modifier: Modifier = Modifier) {
    AutoSizeText(
        text, fontSize = 17.sp, minFontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = color,
        modifier = modifier.shadow(3.dp, RoundedCornerShape(20.dp)).background(Color.White, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 7.dp)
    )
}

/** Lớp phủ kết quả. */
@Composable
fun ResultOverlay(emoji: String, title: String, message: String, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        // cuộn được để màn thấp (điện thoại nằm ngang, cỡ chữ lớn) vẫn thấy đủ nút
        Card(Modifier.safeDrawingPadding().padding(16.dp).widthIn(max = 440.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(emoji, fontSize = 52.sp)
                AutoSizeText(title, fontSize = 26.sp, minFontSize = 16.sp, maxLines = 2, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Text(message, fontSize = 16.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                content()
            }
        }
    }
}

/**
 * Vòng lặp game: gọi [update] mỗi khung hình với dt (giây, tối đa 1/30 để không nhảy cóc khi giật lag).
 * Trả về bộ đếm khung hình; đọc nó trong Canvas để Canvas vẽ lại mỗi khung.
 */
/** true = tạm dừng vòng lặp game (BaseActivity bật khi mất mạng lúc đang chơi). */
val LocalGamePaused = androidx.compose.runtime.compositionLocalOf { false }

@Composable
fun rememberGameLoop(key: Any? = Unit, update: (Float) -> Unit): MutableLongState {
    val frame = remember { mutableLongStateOf(0L) }
    val paused by rememberUpdatedState(LocalGamePaused.current)
    LaunchedEffect(key) {
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = ((now - last) / 1e9f).coerceIn(0f, 1f / 30f)
                last = now
                // tạm dừng (vd. mất mạng): không chạy logic game / đồng hồ, khung hình đứng yên
                if (!paused) { update(dt); frame.longValue++ }
            }
        }
    }
    return frame
}

private val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }

/** Vẽ emoji căn giữa tại (x, y). */
fun DrawScope.drawEmoji(e: String, x: Float, y: Float, size: Float, alpha: Float = 1f) {
    emojiPaint.textSize = size
    emojiPaint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
    val fm = emojiPaint.fontMetrics
    drawContext.canvas.nativeCanvas.drawText(e, x, y - (fm.ascent + fm.descent) / 2, emojiPaint)
}

/** Vẽ chữ đậm căn giữa tại (x, y), có viền để dễ đọc trên nền màu. */
fun DrawScope.drawLabel(s: String, x: Float, y: Float, size: Float, color: Color, alpha: Float = 1f, stroke: Color? = Color.White) {
    textPaint.textSize = size
    val fm = textPaint.fontMetrics
    val by = y - (fm.ascent + fm.descent) / 2
    val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
    if (stroke != null) {
        textPaint.style = Paint.Style.STROKE; textPaint.strokeWidth = size / 7f
        textPaint.color = stroke.toArgb(); textPaint.alpha = a
        drawContext.canvas.nativeCanvas.drawText(s, x, by, textPaint)
    }
    textPaint.style = Paint.Style.FILL
    textPaint.color = color.toArgb(); textPaint.alpha = a
    drawContext.canvas.nativeCanvas.drawText(s, x, by, textPaint)
}

/** Nút tròn nhấn giữ (onHold(true) khi chạm, onHold(false) khi nhả); nhiều nút bấm cùng lúc được. */
@Composable
fun HoldButton(symbol: String, color: Color, size: Dp, label: String? = null, onHold: (Boolean) -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    Box(
        Modifier.size(size).shadow(if (pressed) 2.dp else 8.dp, CircleShape)
            .background(if (pressed) lerp(color, Color.Black, 0.2f) else color, CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume()
                    pressed = true; onHold(true)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                        c.consume()
                        if (!c.pressed) break
                    }
                    pressed = false; onHold(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(symbol, fontSize = (size.value * 0.36f).sp, color = Color.White, fontWeight = FontWeight.ExtraBold)
            if (label != null) AutoSizeText(label, Modifier.widthIn(max = size * 0.8f), fontSize = 14.sp, minFontSize = 9.sp, color = Color.White, fontWeight = FontWeight.ExtraBold)
        }
    }
}

/** Hàng nút kết quả: các nút chia đều chiều ngang, chữ tự thu nhỏ nên không bị cắt. */
@Composable
fun ResultButtons(vararg buttons: Triple<String, Color, () -> Unit>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        buttons.forEach { (label, color, onClick) -> BigButton(label, onClick, Modifier.weight(1f), color = color) }
    }
}
