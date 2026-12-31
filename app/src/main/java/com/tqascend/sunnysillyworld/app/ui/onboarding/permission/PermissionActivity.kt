package com.tqascend.sunnysillyworld.app.ui.onboarding.permission

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.tqascend.sunnysillyworld.app.util.Analytics
import com.tqascend.sunnysillyworld.app.util.PermissionHelper
import com.tqascend.sunnysillyworld.app.util.checkPermissions
import com.tqascend.sunnysillyworld.app.util.declared
import com.tqascend.sunnysillyworld.app.util.goToSettings
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText
import com.tqascend.sunnysillyworld.app.ui.common.FloatingBubbles
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.base.open
import com.tqascend.sunnysillyworld.app.ui.base.NativeInline
import com.tqascend.sunnysillyworld.app.ui.home.HomeActivity
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class PermissionActivity : com.tqascend.sunnysillyworld.app.ui.base.BaseActivity() {
    override val nativeInline =
        com.tqascend.sunnysillyworld.app.ui.base.NativeInline(R.string.native_per)
    @Composable
    override fun ScreenContent() {
        PermissionScreen {
            getSharedPreferences("app", Context.MODE_PRIVATE).edit().putBoolean("onboarded", true).apply()
            com.tqascend.sunnysillyworld.app.util.Analytics.log("permission_continue")
            showInter { open(com.tqascend.sunnysillyworld.app.ui.home.HomeActivity::class.java, clearTask = true) }
        }
    }
}

fun needsNotificationPermission(ctx: Context): Boolean = !ctx.checkPermissions(com.tqascend.sunnysillyworld.app.util.PermissionHelper.notificationPermission)

fun hasStoragePermission(ctx: Context): Boolean = !com.tqascend.sunnysillyworld.app.util.PermissionHelper.needsStorageForPick || ctx.checkPermissions(
    com.tqascend.sunnysillyworld.app.util.PermissionHelper.storagePermission)

private fun Context.findActivity(): Activity? = generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()

@Composable
fun PermissionScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    // Giống AnimalMaker: Android 12 trở xuống chỉ hiện quyền Ảnh/bộ nhớ, Android 13+ chỉ hiện quyền Thông báo
    val showStorage = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
    var granted by remember { mutableStateOf(!needsNotificationPermission(ctx)) }
    var photoGranted by remember { mutableStateOf(hasStoragePermission(ctx)) }
    var denyCount by rememberSaveable { mutableIntStateOf(0) }
    var photoDenyCount by rememberSaveable { mutableIntStateOf(0) }
    // nút Tiếp tục hiện sau 3 giây (giống AnimalMaker)
    var showContinue by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(3000); showContinue = true }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        granted = !needsNotificationPermission(ctx)
        photoGranted = hasStoragePermission(ctx)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val ok = res.isNotEmpty() && res.values.all { it }
        granted = ok; if (!ok) denyCount++
        com.tqascend.sunnysillyworld.app.util.Analytics.log(if (ok) "permission_notification_granted" else "permission_notification_denied")
    }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val ok = res.isNotEmpty() && res.values.all { it }
        photoGranted = ok; if (!ok) photoDenyCount++
        com.tqascend.sunnysillyworld.app.util.Analytics.log(if (ok) "permission_storage_granted" else "permission_storage_denied")
    }
    fun onToggle() {
        when {
            granted -> Toast.makeText(ctx, ctx.getString(R.string.perm_granted), Toast.LENGTH_SHORT).show()
            denyCount >= 2 -> ctx.findActivity()?.goToSettings()
            else -> launcher.launch(com.tqascend.sunnysillyworld.app.util.PermissionHelper.notificationPermission)
        }
    }
    fun onPhotoToggle() {
        when {
            photoGranted -> Toast.makeText(ctx, ctx.getString(R.string.perm_photos_granted), Toast.LENGTH_SHORT).show()
            photoDenyCount >= 2 -> ctx.findActivity()?.goToSettings()
            else -> photoLauncher.launch(ctx.declared(com.tqascend.sunnysillyworld.app.util.PermissionHelper.storagePermission))
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFFF3F6FB))) {
        val compact = maxHeight < 560.dp
        // phần đầu cong màu xanh có hình khiên
        Box(
            Modifier.fillMaxWidth().height(if (compact) 260.dp else 330.dp)
                .background(Brush.linearGradient(listOf(Color(0xFF26A69A), Color(0xFF42A5F5))), RoundedCornerShape(bottomStart = 48.dp, bottomEnd = 48.dp))
        ) { com.tqascend.sunnysillyworld.app.ui.common.FloatingBubbles(count = 10) }
        Column(
            Modifier.align(Alignment.TopCenter).safeDrawingPadding().widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 22.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(if (compact) 8.dp else 20.dp))
                val pulse by rememberInfiniteTransition(label = "p").animateFloat(1f, 1.07f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "s")
                val shield = if (compact) 84.dp else 120.dp
                Box(Modifier.size(shield).scale(pulse).shadow(14.dp, CircleShape).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Text("🛡️", fontSize = if (compact) 44.sp else 64.sp)
                }
                Spacer(Modifier.height(if (compact) 8.dp else 14.dp))
                com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                    stringResource(R.string.perm_title),
                    fontSize = 30.sp,
                    minFontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(stringResource(R.string.perm_intro), fontSize = 15.sp, textAlign = TextAlign.Center, color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                Spacer(Modifier.height(if (compact) 20.dp else 36.dp))
                if (showStorage) PermissionRow("🖼️", Color(0xFFFFB300), stringResource(R.string.perm_photos), stringResource(R.string.perm_photos_desc), photoGranted, ::onPhotoToggle)
                else PermissionRow("🔔", Color(0xFFFF7043), stringResource(R.string.perm_notif), stringResource(R.string.perm_notif_desc), granted, ::onToggle)
                Spacer(Modifier.height(16.dp))
                Text("ℹ️  " + stringResource(R.string.perm_note), fontSize = 13.sp, color = Color(0xFF78909C), textAlign = TextAlign.Center)
            }
            if (showContinue) Box(
                Modifier.fillMaxWidth().height(56.dp).shadow(10.dp, CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFF26A69A), Color(0xFF42A5F5))), CircleShape)
                    .clip(CircleShape).clickable(onClick = onDone),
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
            else Spacer(Modifier.height(56.dp))
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun PermissionRow(emoji: String, color: Color, title: String, desc: String, on: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().shadow(10.dp, RoundedCornerShape(24.dp)).background(Color.White, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp)).clickable(onClick = onToggle).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(56.dp).background(color.copy(alpha = 0.16f), RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 30.sp)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                title,
                fontSize = 18.sp,
                minFontSize = 13.sp,
                maxLines = 2,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF263238)
            )
            Text(desc, fontSize = 13.sp, color = Color(0xFF607D8B))
        }
        Switch(
            checked = on, onCheckedChange = { onToggle() },
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF26A69A), checkedThumbColor = Color.White)
        )
    }
}
