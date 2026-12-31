package com.tqascend.sunnysillyworld.app.util

import android.content.Context
import android.os.Build
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import com.tqascend.sunnysillyworld.app.model.Config
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Phản hồi của người dùng gửi về: feedback/{id} trên Realtime Database (xem trong Firebase Console).
 * Dùng cho "Đã thanh toán nhưng chưa nhận được Premium": kèm sẵn các giao dịch Google Play đang có trên máy
 * (mã đơn hàng, gói, trạng thái) để đối chiếu trong Play Console → Order management.
 */
object Feedback {
    /** Tối đa số ảnh đính kèm; mỗi ảnh thu về cạnh dài ≤ 1280px, JPEG (lưu dạng base64). */
    const val MAX_IMAGES = 3

    /** Đọc ảnh người dùng chọn → JPEG base64 (null nếu lỗi). */
    suspend fun encodeImage(ctx: Context, uri: android.net.Uri): String? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val cr = ctx.contentResolver
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1280) sample *= 2
            var bmp = cr.openInputStream(uri)?.use {
                android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
            val long = maxOf(bmp.width, bmp.height)
            if (long > 1280) bmp = android.graphics.Bitmap.createScaledBitmap(bmp, bmp.width * 1280 / long, bmp.height * 1280 / long, true)
            val out = java.io.ByteArrayOutputStream()
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, out)
            android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP)
        }.getOrNull()
    }

    /**
     * Mở ứng dụng email của người dùng, điền sẵn: gửi tới [Config.SUPPORT_EMAIL], tiêu đề, nội dung
     * (tin nhắn + mã đơn hàng + thông tin máy) và đính kèm ảnh. Người dùng chỉ cần bấm Gửi.
     */
    fun emailIntent(ctx: Context, message: String, contact: String, photos: List<android.net.Uri>): android.content.Intent {
        val user = runCatching { if (FirebaseApp.getApps(ctx).isEmpty()) null else FirebaseAuth.getInstance().currentUser }.getOrNull()
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
        val body = buildString {
            appendLine(message.trim()); appendLine()
            appendLine("----------")
            if (contact.isNotBlank()) appendLine("Contact: ${contact.trim()}")
            appendLine("Account: ${user?.email ?: "guest"} (uid: ${user?.uid ?: "-"})")
            appendLine("Premium active: ${NoAds.isActive} (until: ${if (NoAds.until.value > 0) SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(NoAds.until.value) else "-"})")
            appendLine("Device time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(System.currentTimeMillis())} (${TimeZone.getDefault().id})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}) · App ${version}")
        }
        val subject = "[Sunny Silly World] Premium (points) issue"
        val to = arrayOf(Config.SUPPORT_EMAIL)
        return android.content.Intent(if (photos.size > 1) android.content.Intent.ACTION_SEND_MULTIPLE else android.content.Intent.ACTION_SEND).apply {
            type = if (photos.isEmpty()) "message/rfc822" else "image/*"
            putExtra(android.content.Intent.EXTRA_EMAIL, to)
            putExtra(android.content.Intent.EXTRA_SUBJECT, subject)
            putExtra(android.content.Intent.EXTRA_TEXT, body)
            when (photos.size) {
                0 -> {}
                1 -> putExtra(android.content.Intent.EXTRA_STREAM, photos[0])
                else -> putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, ArrayList(photos))
            }
            if (photos.isNotEmpty()) {
                clipData = android.content.ClipData.newRawUri("", photos[0]).also { c -> photos.drop(1).forEach { c.addItem(android.content.ClipData.Item(it)) } }
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            // chỉ hiện các ứng dụng email (Gmail…)
            selector = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
        }
    }

    suspend fun sendPaymentIssue(ctx: Context, message: String, email: String, images: List<String> = emptyList()): Boolean = runCatching {
        if (FirebaseApp.getApps(ctx).isEmpty()) return false
        val db = (Config.RTDB_URL.ifBlank { null }?.let { FirebaseDatabase.getInstance(it) } ?: FirebaseDatabase.getInstance()).reference
        val user = FirebaseAuth.getInstance().currentUser
        val now = System.currentTimeMillis()
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty()
        db.child("feedback").push().setValue(mapOf(
            "type" to "premium_points_issue",
            "message" to message.trim().take(1000),
            "email" to email.trim().take(100),
            "uid" to (user?.uid ?: ""),
            "accountEmail" to (user?.email ?: ""),
            "premiumActive" to NoAds.isActive,
            "premiumUntil" to NoAds.until.value,
            "deviceTime" to now,
            "deviceTimeText" to SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(now),
            "timeZone" to TimeZone.getDefault().id,
            "device" to "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})",
            "appVersion" to version,
            // ảnh đính kèm (base64 JPEG): xem bằng cách dán "data:image/jpeg;base64,<chuỗi>" vào trình duyệt
            "images" to images.take(MAX_IMAGES).mapIndexed { i, b -> "img$i" to b }.toMap(),
            "createdAt" to ServerValue.TIMESTAMP
        )).await()
        true
    }.getOrDefault(false)
}
