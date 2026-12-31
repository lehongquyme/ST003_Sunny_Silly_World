package com.tqascend.sunnysillyworld.app.ui.common

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.data.UserProfile
import com.tqascend.sunnysillyworld.app.data.UserRepo

/** Ảnh đại diện tròn: ảnh đã chọn > emoji > chữ cái đầu của tên > 👤 (chưa đăng nhập). */
@Composable
fun UserAvatar(p: com.tqascend.sunnysillyworld.app.data.UserProfile?, size: Dp, modifier: Modifier = Modifier) {
    val photo = remember(p?.avatarPhoto) { p?.avatarPhoto?.let(com.tqascend.sunnysillyworld.app.data.UserRepo.Companion::decodeAvatar) }
    Box(modifier.size(size).clip(CircleShape).background(Color(0xFFFFF3E0)), contentAlignment = Alignment.Center) {
        when {
            photo != null -> Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            !p?.avatarEmoji.isNullOrBlank() -> Text(p!!.avatarEmoji!!, fontSize = (size.value * 0.55f).sp)
            p != null && p.name.isNotBlank() -> Text(
                p.name.trim().first().uppercase(), fontSize = (size.value * 0.45f).sp,
                fontWeight = FontWeight.ExtraBold, color = Color(0xFFE65100)
            )
            else -> Text("👤", fontSize = (size.value * 0.5f).sp)
        }
    }
}
