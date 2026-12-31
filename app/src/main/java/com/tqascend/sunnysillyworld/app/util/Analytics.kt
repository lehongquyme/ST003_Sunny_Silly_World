package com.tqascend.sunnysillyworld.app.util

import android.os.Bundle
import android.util.Log
import com.leking.ads.event.AdmobEvent

/**
 * Log event lên Firebase qua Adsmod (giống Analytics của ST002).
 * Tên event chỉ gồm chữ thường, số, dấu gạch dưới, tối đa 40 ký tự (giới hạn của Firebase).
 */
object Analytics {
    fun log(name: String, item: String? = null) {
        val event = name.lowercase().replace(Regex("[^a-z0-9_]"), "_").take(40)
        val bundle = Bundle().apply { if (item != null) putString("item", item) }
        Log.d("Analytics", "$event ${item.orEmpty()}")
        runCatching { AdmobEvent.logEvent(Str.app, event, bundle) }
    }
}
