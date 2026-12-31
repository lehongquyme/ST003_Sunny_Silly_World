package com.tqascend.sunnysillyworld.app.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.staticCompositionLocalOf

/** Kiểm tra mạng dùng chung cho mọi thao tác cần Firebase / quảng cáo. */
object Net {
    fun isOnline(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * `whenOnline { ... }`: có mạng thì chạy ngay, mất mạng thì hiện hộp thoại "Mất kết nối mạng" (không chạy).
     * BaseActivity cung cấp giá trị thật; ngoài BaseActivity thì chạy luôn.
     */
    val LocalWhenOnline = staticCompositionLocalOf<(() -> Unit) -> Unit> { { it() } }

    /** Trạng thái mạng hiện tại (cập nhật trực tiếp) do BaseActivity cung cấp. */
    val LocalOnline = staticCompositionLocalOf { true }
}
