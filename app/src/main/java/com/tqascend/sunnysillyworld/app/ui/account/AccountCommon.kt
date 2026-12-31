package com.tqascend.sunnysillyworld.app.ui.account

import android.app.Activity
import android.content.Intent
import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.ui.common.AppBarShell
import com.tqascend.sunnysillyworld.app.ui.common.AppBarTitle
import com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText
import com.tqascend.sunnysillyworld.app.ui.common.BackButton
import com.tqascend.sunnysillyworld.app.ui.common.FloatingBubbles
import com.tqascend.sunnysillyworld.app.ui.home.HomeActivity

internal val AccOrange = Color(0xFFFF7043)

/** Khung chung các màn tài khoản: đầu cong màu, tiêu đề, thẻ trắng chứa form; cuộn được và tránh bàn phím. */
@Composable
internal fun AccountScaffold(
    title: String,
    onBack: () -> Unit,
    header: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(Modifier.fillMaxSize().background(Color(0xFFF3F6FB))) {
        Box(
            Modifier.fillMaxWidth().height(220.dp)
                .background(Brush.linearGradient(listOf(Color(0xFF7E57C2), AccOrange)), RoundedCornerShape(bottomStart = 48.dp, bottomEnd = 48.dp))
        ) { com.tqascend.sunnysillyworld.app.ui.common.FloatingBubbles(count = 10) }
        Column(
            Modifier.align(Alignment.TopCenter).safeDrawingPadding().imePadding().widthIn(max = 520.dp).fillMaxSize()
                .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            com.tqascend.sunnysillyworld.app.ui.common.AppBarShell(
                left = {
                    com.tqascend.sunnysillyworld.app.ui.common.BackButton(
                        onBack
                    )
                },
                center = {
                    com.tqascend.sunnysillyworld.app.ui.common.AppBarTitle(
                        title,
                        Color.White
                    )
                })
            header()
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(28.dp)).background(Color.White, RoundedCornerShape(28.dp)).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Biểu tượng tròn + mô tả ở phần đầu màn. */
@Composable
internal fun AccountHeader(emoji: String, desc: String) {
    Box(Modifier.size(84.dp).shadow(14.dp, CircleShape).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = 44.sp)
    }
    Spacer(Modifier.height(10.dp))
    com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
        desc,
        fontSize = 15.sp,
        minFontSize = 11.sp,
        maxLines = 3,
        color = Color.White,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center
    )
}

@Composable
internal fun AccountField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    error: String? = null,
    keyboard: KeyboardType = KeyboardType.Text,
    ime: ImeAction = ImeAction.Next,
    password: Boolean = false,
    enabled: Boolean = true,
    onDone: () -> Unit = {}
) {
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label, maxLines = 1) },
        singleLine = true, enabled = enabled, isError = error != null,
        supportingText = error?.let { { Text(it) } },
        visualTransformation = if (password && !show) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard, imeAction = ime),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
        trailingIcon = if (password) { { Text(if (show) "🙈" else "👁", fontSize = 20.sp, modifier = Modifier.clip(CircleShape).clickable { show = !show }.padding(8.dp)) } } else null,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = AccOrange, focusedLabelColor = AccOrange, cursorColor = AccOrange),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Nút chính có trạng thái đang xử lý. */
@Composable
internal fun AccountButton(text: String, loading: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(54.dp).shadow(8.dp, CircleShape)
            .background(Brush.horizontalGradient(listOf(Color(0xFFFF9800), AccOrange)), CircleShape)
            .clip(CircleShape).clickable(enabled = !loading, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(26.dp), color = Color.White, strokeWidth = 3.dp)
        else com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
            text,
            Modifier.padding(horizontal = 16.dp),
            fontSize = 18.sp,
            minFontSize = 12.sp,
            color = Color.White,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

/** Dòng "── hoặc ──" ngăn cách nút chính và nút Google. */
@Composable
internal fun OrDivider() {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(Color(0x334E342E)))
        Text(stringResource(R.string.acc_or), Modifier.padding(horizontal = 12.dp), color = Color(0xFF8D6E63), fontSize = 14.sp)
        Box(Modifier.weight(1f).height(1.dp).background(Color(0x334E342E)))
    }
}

/** Nút "Tiếp tục với Google" (nền trắng, viền xám, chữ G màu). */
@Composable
internal fun GoogleButton(loading: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(54.dp).shadow(4.dp, CircleShape)
            .background(Color.White, CircleShape)
            .border(1.dp, Color(0xFFDADCE0), CircleShape)
            .clip(CircleShape).clickable(enabled = !loading, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(26.dp), color = Color(0xFF4285F4), strokeWidth = 3.dp)
        else Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("G", color = Color(0xFF4285F4), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(10.dp))
            com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                stringResource(R.string.acc_google_btn), fontSize = 17.sp, minFontSize = 12.sp,
                color = Color(0xFF3C4043), fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
internal fun AccountLink(text: String, onClick: () -> Unit) {
    Text(
        text, color = AccOrange, fontWeight = FontWeight.Bold, fontSize = 15.sp, textAlign = TextAlign.Center,
        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp)
    )
}

@Composable
internal fun ErrorText(msg: String?) {
    if (msg != null) Text(msg, color = Color(0xFFD32F2F), fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

internal fun validEmail(s: String) = Patterns.EMAIL_ADDRESS.matcher(s.trim()).matches()

internal fun emailError(s: String): Int? = if (!validEmail(s)) R.string.err_email_invalid else null
internal fun passwordError(s: String): Int? = if (s.length < 6) R.string.err_password_short else null

/** Đăng nhập / đăng ký xong: về Home (đóng các màn tài khoản) rồi mở màn sửa thông tin. */
/** Đăng nhập tài khoản đã có → về thẳng Home (đóng các màn đăng nhập / game phía trên). */
internal fun Activity.goHomeAfterAuth() {
    startActivity(
        Intent(this, com.tqascend.sunnysillyworld.app.ui.home.HomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    )
    finish()
}

internal fun Activity.goProfileAfterAuth() {
    startActivities(
        arrayOf(
            Intent(this, com.tqascend.sunnysillyworld.app.ui.home.HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            Intent(this, ProfileActivity::class.java)
        )
    )
    finish()
}
