package com.tqascend.sunnysillyworld.app.ui.noads

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.model.Config
import com.tqascend.sunnysillyworld.app.ui.account.AccountButton
import com.tqascend.sunnysillyworld.app.ui.account.AccountHeader
import com.tqascend.sunnysillyworld.app.ui.account.AccountLink
import com.tqascend.sunnysillyworld.app.ui.account.AccountScaffold
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.util.Analytics
import com.tqascend.sunnysillyworld.app.util.NoAds
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import com.tqascend.sunnysillyworld.app.data.UserRepo
import com.tqascend.sunnysillyworld.app.data.ScoreRepo
import com.tqascend.sunnysillyworld.app.ui.base.open
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch

/**
 * Màn Premium: ĐỔI ĐIỂM lấy thời gian không quảng cáo (500 điểm = 1 ngày, 3000 = 7 ngày, 12000 = 1 tháng).
 * Cần đăng nhập (điểm gắn với tài khoản). Đổi thêm khi còn hạn thì cộng dồn thời gian.
 */
@AndroidEntryPoint
class NoAdsActivity : BaseActivity() {
    @Inject lateinit var users: UserRepo
    @Inject lateinit var scoreRepo: ScoreRepo

    @Composable
    override fun ScreenContent() {
        val active by NoAds.active.collectAsState()
        val until by NoAds.until.collectAsState()
        val profile by users.profile.collectAsState()
        // cùng nguồn Firebase với Home và Bảng xếp hạng
        val pts by users.points.collectAsState()
        val points = pts.available   // = tổng điểm ở Home và Bảng xếp hạng
        val loggedIn = profile != null
        var selected by rememberSaveable { mutableStateOf(NoAds.Pack.WEEK) }
        var confirm by remember { mutableStateOf(false) }
        var working by remember { mutableStateOf(false) }
        var feedbackOpen by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        if (feedbackOpen) PaymentFeedbackDialog { feedbackOpen = false }
        val fmt = remember { java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.getDefault()) }
        val labels = mapOf(
            NoAds.Pack.DAY to stringResource(R.string.noads_day),
            NoAds.Pack.WEEK to stringResource(R.string.noads_week),
            NoAds.Pack.MONTH to stringResource(R.string.noads_month)
        )

        fun redeem() {
            working = true
            scope.launch {
                val r = users.redeemNoAds(selected)
                working = false
                val msg = when (r) {
                    is UserRepo.RedeemResult.Ok -> { Analytics.log("noads_redeem", selected.id); getString(R.string.noads_done, fmt.format(r.until)) }
                    is UserRepo.RedeemResult.NotEnough -> getString(R.string.noads_need, selected.cost - r.have)
                    UserRepo.RedeemResult.NotLoggedIn -> getString(R.string.noads_login)
                    UserRepo.RedeemResult.Failed -> getString(R.string.fb_failed)
                }
                Toast.makeText(this@NoAdsActivity, msg, Toast.LENGTH_LONG).show()
            }
        }
        if (confirm) androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = false },
            icon = { Text("👑", fontSize = 30.sp) },
            title = { Text(stringResource(R.string.noads_title), fontWeight = FontWeight.ExtraBold) },
            text = { Text(stringResource(R.string.noads_confirm, selected.cost, labels[selected].orEmpty()), textAlign = TextAlign.Center) },
            confirmButton = { androidx.compose.material3.Button(onClick = { confirm = false; whenOnline { redeem() } }) { Text(stringResource(R.string.noads_redeem)) } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } }
        )

        AccountScaffold(
            stringResource(R.string.noads_title), ::finish,
            header = { AccountHeader("👑", if (active) stringResource(R.string.noads_until, fmt.format(until)) else stringResource(R.string.noads_sub)) }
        ) {
            listOf("🚫" to R.string.noads_b1, "⚡" to R.string.noads_b2, "⭐" to R.string.noads_b3).forEach { (e, t) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e, fontSize = 20.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(t), fontSize = 16.sp, color = Color(0xFF4E342E), fontWeight = FontWeight.SemiBold)
                }
            }
            // điểm hiện có
            if (loggedIn) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                com.tqascend.sunnysillyworld.app.ui.common.Pill(
                    if (pts.ready) stringResource(R.string.noads_points, points) else stringResource(R.string.points_loading),
                    color = Color(0xFF6A1B9A))
            }
            NoAds.Pack.entries.forEach { pack ->
                PlanCard(
                    title = labels[pack].orEmpty(),
                    price = stringResource(R.string.noads_cost, pack.cost),
                    best = pack == NoAds.Pack.MONTH,
                    selected = selected == pack,
                    enough = !loggedIn || !pts.ready || points >= pack.cost
                ) { selected = pack }
            }
            when {
                !loggedIn -> AccountButton(stringResource(R.string.noads_login), false) {
                    open(com.tqascend.sunnysillyworld.app.ui.account.LoginActivity::class.java)
                }
                // chưa tải xong điểm từ Firebase (thường do mất mạng) → không báo "thiếu điểm" sai
                !pts.ready -> AccountButton(stringResource(R.string.points_loading), false) { whenOnline { } }
                points < selected.cost -> AccountButton(stringResource(R.string.noads_need, selected.cost - points), false) {
                    Toast.makeText(this@NoAdsActivity, getString(R.string.noads_need, selected.cost - points), Toast.LENGTH_SHORT).show()
                }
                else -> AccountButton(stringResource(R.string.noads_redeem), working) { if (!working) whenOnline { confirm = true } }
            }
            Text(stringResource(R.string.noads_terms), fontSize = 12.sp, color = Color(0xFF8D6E63),
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            // đã đổi điểm mà chưa có Premium → gửi phản hồi (tin nhắn + ảnh)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                AccountLink(stringResource(R.string.fb_link)) { feedbackOpen = true }
            }
        }
    }
}

/** Hộp thoại "Đã thanh toán nhưng chưa có Premium": tin nhắn + ảnh (tối đa 3) + email liên hệ (tuỳ chọn). */
@Composable
private fun PaymentFeedbackDialog(onClose: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    val images = remember { mutableStateListOf<String>() }
    val photoUris = remember { mutableStateListOf<android.net.Uri>() }
    val pick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(com.tqascend.sunnysillyworld.app.util.Feedback.MAX_IMAGES)
    ) { uris ->
        scope.launch {
            uris.forEach { u ->
                if (images.size < com.tqascend.sunnysillyworld.app.util.Feedback.MAX_IMAGES)
                    com.tqascend.sunnysillyworld.app.util.Feedback.encodeImage(ctx, u)?.let { images.add(it); photoUris.add(u) }
            }
        }
    }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    fun hideKeyboard() { focus.clearFocus(); keyboard?.hide() }
    androidx.compose.material3.AlertDialog(
        // bấm ra ngoài / Back: chỉ hạ bàn phím, KHÔNG đóng hộp thoại (tránh mất nội dung đang gõ);
        // chưa nhập gì thì mới đóng. Muốn đóng hẳn: nút Huỷ.
        onDismissRequest = {
            hideKeyboard()
            if (!sending && msg.isBlank() && email.isBlank() && images.isEmpty()) onClose()
        },
        icon = { Text("💬", fontSize = 30.sp) },
        title = { Text(stringResource(R.string.fb_title), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center) },
        text = {
            Column(
                Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())
                    // chạm vào chỗ trống trong hộp thoại → hạ bàn phím
                    .pointerInput(Unit) { detectTapGestures { hideKeyboard() } },
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.fb_desc), fontSize = 14.sp)
                androidx.compose.material3.OutlinedTextField(msg, { msg = it.take(1000) }, Modifier.fillMaxWidth().heightIn(min = 100.dp),
                    placeholder = { Text(stringResource(R.string.fb_hint)) })
                // ảnh đính kèm: bấm ✕ để bỏ ảnh
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    images.forEachIndexed { i, b64 ->
                        val bmp = remember(b64) { com.tqascend.sunnysillyworld.app.data.UserRepo.decodeAvatar(b64) }
                        Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFEEEEEE))) {
                            bmp?.let { androidx.compose.foundation.Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
                            Text("✕", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.TopEnd).background(Color(0x99000000), RoundedCornerShape(bottomStart = 8.dp))
                                    .clickable { images.removeAt(i); photoUris.removeAt(i) }.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                    if (images.size < com.tqascend.sunnysillyworld.app.util.Feedback.MAX_IMAGES) Box(
                        Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).border(1.5.dp, Color(0xFFBDBDBD), RoundedCornerShape(10.dp))
                            .clickable { hideKeyboard(); pick.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        contentAlignment = Alignment.Center
                    ) { Text("📷+", fontSize = 18.sp) }
                }
                Text(stringResource(R.string.fb_photo_hint), fontSize = 12.sp, color = Color(0xFF8D6E63))
                androidx.compose.material3.OutlinedTextField(email, { email = it.take(100) }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(stringResource(R.string.fb_email)) },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Email))
            }
        },
        confirmButton = {
            androidx.compose.material3.Button(enabled = !sending && (msg.isNotBlank() || images.isNotEmpty()), onClick = {
                hideKeyboard()
                sending = true
                scope.launch {
                    // 1) lưu lên Firebase (feedback/) để đối chiếu; 2) mở app email gửi tới hộp thư hỗ trợ kèm ảnh
                    val ok = com.tqascend.sunnysillyworld.app.util.Feedback.sendPaymentIssue(ctx, msg, email, images.toList())
                    sending = false
                    val mail = com.tqascend.sunnysillyworld.app.util.Feedback.emailIntent(ctx, msg, email, photoUris.toList())
                    val opened = runCatching { ctx.startActivity(mail) }.isSuccess
                    Toast.makeText(ctx, if (ok || opened) R.string.fb_sent else R.string.fb_failed, Toast.LENGTH_LONG).show()
                    if (ok || opened) onClose()
                }
            }) {
                if (sending) CircularProgressIndicatorSmall() else Text(stringResource(R.string.fb_send))
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onClose, enabled = !sending) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun CircularProgressIndicatorSmall() =
    androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)

@Composable
private fun PlanCard(title: String, price: String, best: Boolean, selected: Boolean, enough: Boolean, onClick: () -> Unit) {
    val accent = Color(0xFFFF8F00)
    Box {
        Row(
            Modifier.fillMaxWidth().padding(top = if (best) 10.dp else 0.dp)
                .shadow(if (selected) 6.dp else 2.dp, RoundedCornerShape(20.dp))
                .background(if (selected) Color(0xFFFFF8E1) else Color.White, RoundedCornerShape(20.dp))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) accent else Color(0xFFE0E0E0), RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(22.dp).border(2.dp, if (selected) accent else Color(0xFFBDBDBD), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) { if (selected) Box(Modifier.size(12.dp).background(accent, RoundedCornerShape(6.dp))) }
            Spacer(Modifier.width(14.dp))
            Text(title, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF3E2723))
            Text(price, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = if (enough) accent else Color(0xFFBDBDBD))
        }
        if (best) Text(
            stringResource(R.string.noads_best), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 16.dp)
                .background(Color(0xFFE53935), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}
