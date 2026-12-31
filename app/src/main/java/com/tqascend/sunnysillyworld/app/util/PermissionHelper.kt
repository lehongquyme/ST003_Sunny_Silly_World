package com.tqascend.sunnysillyworld.app.util

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.tqascend.sunnysillyworld.app.R

/** Giống PermissionHelper của AnimalMaker. */
object PermissionHelper {
    /** Android 13+: READ_MEDIA_IMAGES (không dùng vì chọn ảnh bằng ACTION_PICK); thấp hơn: quyền bộ nhớ. */
    val storagePermission: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
        else arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE, Manifest.permission.READ_EXTERNAL_STORAGE)

    val notificationPermission: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray()

    /** Android 13+ không cần quyền để chọn ảnh bằng ACTION_PICK. */
    val needsStorageForPick: Boolean get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
}

/** Chỉ giữ quyền có khai báo trong manifest: quyền không khai báo hệ thống sẽ tự từ chối. */
fun Context.declared(list: Array<String>): Array<String> {
    val d = runCatching { packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS).requestedPermissions }
        .getOrNull()?.toSet().orEmpty()
    return list.filter { it in d }.toTypedArray()
}

fun Context.checkPermissions(list: Array<String>): Boolean =
    declared(list).all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

/** Bị từ chối nhiều lần thì hỏi mở Cài đặt của app (giống goToSettings của AnimalMaker). */
fun Activity.goToSettings() {
    AlertDialog.Builder(this)
        .setTitle(R.string.go_to_setting_title)
        .setMessage(R.string.go_to_setting_message)
        .setPositiveButton(R.string.settings) { d, _ ->
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            d.dismiss()
        }
        .setNegativeButton(R.string.cancel) { d, _ -> d.dismiss() }
        .setCancelable(false)
        .show()
}

// Intent chọn ảnh giống AnimalMaker (ACTION_PICK, kiểu ảnh)
fun pickImageIntent(): Intent = Intent(Intent.ACTION_PICK).apply { type = "image/*" }
