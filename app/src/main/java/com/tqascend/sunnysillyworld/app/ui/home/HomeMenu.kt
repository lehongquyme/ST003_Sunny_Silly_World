package com.tqascend.sunnysillyworld.app.ui.home

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.ui.common.BigButton
import com.tqascend.sunnysillyworld.app.util.AppActions

/** Nội dung menu trượt của Home: Ngôn ngữ, Đánh giá, Chia sẻ, Chính sách. */
@Composable
fun HomeDrawerContent(rated: Boolean, version: String, onLanguage: () -> Unit, onRate: () -> Unit, onShare: () -> Unit, onPolicy: () -> Unit) {
    Column(Modifier.fillMaxHeight()) {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF7E57C2), Color(0xFFFF7043))), RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
                .statusBarsPadding().padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Box(Modifier.size(72.dp).background(Color.White, RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) { Text("🎮", fontSize = 40.sp) }
            Spacer(Modifier.height(12.dp))
            Text("Sunny Silly World", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text(stringResource(R.string.menu_tagline), fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 2)
        }
        // danh sách cuộn được: tablet nằm ngang / màn thấp vẫn bấm được hết mục
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MenuItem("🌐", stringResource(R.string.menu_language), Color(0xFF42A5F5), onLanguage)
            if (!rated) MenuItem("⭐", stringResource(R.string.menu_rate), Color(0xFFFFB300), onRate)
            MenuItem("📤", stringResource(R.string.menu_share), Color(0xFFAB47BC), onShare)
            MenuItem("🔒", stringResource(R.string.menu_policy), Color(0xFF66BB6A), onPolicy)
        }
        Text(stringResource(R.string.menu_version, version), fontSize = 12.sp, color = Color(0xFF9E9E9E),
            modifier = Modifier.align(Alignment.CenterHorizontally).navigationBarsPadding().padding(12.dp))
    }
}

@Composable
private fun MenuItem(emoji: String, label: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().shadow(3.dp, RoundedCornerShape(18.dp)).background(Color.White, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).background(color.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 22.sp) }
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF4E342E), modifier = Modifier.weight(1f))
        Text("›", fontSize = 26.sp, color = Color(0xFFBDBDBD))
    }
}

/** Hộp thoại đánh giá: 4–5 sao mở Google Play, ít hơn thì cảm ơn. */
@Composable
fun RateDialog(onDismiss: () -> Unit, onRated: () -> Unit) {
    val ctx = LocalContext.current
    var stars by remember { mutableIntStateOf(0) }
    val faces = listOf("🤔", "😢", "😕", "🙂", "😊", "🤩")
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().background(Color.White, RoundedCornerShape(28.dp))
                .verticalScroll(rememberScrollState()).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val s by animateFloatAsState(if (stars > 0) 1.15f else 1f, spring(0.4f), label = "f")
            Text(faces[stars], fontSize = 64.sp, modifier = Modifier.scale(s))
            Text(stringResource(R.string.rate_title), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            Text(stringResource(R.string.rate_desc), fontSize = 14.sp, color = Color(0xFF757575), textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            // 5 sao chia đều theo bề ngang hộp thoại, không tràn trên máy màn nhỏ
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                (1..5).forEach { i ->
                    Text(if (i <= stars) "⭐" else "☆", fontSize = 34.sp, color = Color(0xFFFFB300), maxLines = 1,
                        modifier = Modifier.clip(CircleShape).clickable { stars = i }.padding(2.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            com.tqascend.sunnysillyworld.app.ui.common.BigButton(
                stringResource(R.string.rate_submit),
                {
                    com.tqascend.sunnysillyworld.app.util.AppActions.setRated(ctx)
                    if (stars >= 4) com.tqascend.sunnysillyworld.app.util.AppActions.openStore(
                        ctx
                    )
                    else Toast.makeText(
                        ctx,
                        ctx.getString(R.string.rate_thanks),
                        Toast.LENGTH_SHORT
                    ).show()
                    onRated()
                },
                Modifier.fillMaxWidth(),
                color = Color(0xFFFFA000),
                enabled = stars > 0
            )
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.rate_later), color = Color(0xFF9E9E9E)) }
        }
    }
}
