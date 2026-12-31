package com.tqascend.sunnysillyworld.app.util

import android.content.Context
import com.leking.ads.util.Admob
import com.leking.ads.util.AppOpenManager
import com.tqascend.sunnysillyworld.app.model.Config
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Premium (không quảng cáo) ĐỔI BẰNG ĐIỂM, có hạn theo thời gian:
 *  - 500 điểm → 1 ngày, 3000 điểm → 7 ngày, 12000 điểm → 1 tháng (xem [Config]).
 *  - Còn hạn ([active]) → tắt mọi quảng cáo (inter, reward, native, app-open, video thay thế).
 *  - Hạn ([until]) lưu trên máy + trên server premium/{uid}/until (đổi máy / đăng nhập lại vẫn còn).
 *  - Hết hạn thì tự bật lại quảng cáo (kiểm tra mỗi 30 giây).
 * Việc trừ điểm + ghi server nằm ở UserRepo.redeemNoAds.
 */
object NoAds {
    /** 1 gói đổi điểm. */
    enum class Pack(val id: String, val cost: Int) {
        DAY("day", Config.NOADS_COST_DAY),
        WEEK("week", Config.NOADS_COST_WEEK),
        MONTH("month", Config.NOADS_COST_MONTH);

        /** Hạn mới khi đổi gói này: cộng dồn vào hạn còn lại (nếu còn), không thì tính từ bây giờ. */
        fun extend(from: Long): Long = Calendar.getInstance().apply {
            timeInMillis = from
            when (this@Pack) {
                DAY -> add(Calendar.DAY_OF_YEAR, 1)
                WEEK -> add(Calendar.DAY_OF_YEAR, 7)
                MONTH -> add(Calendar.MONTH, 1)
            }
        }.timeInMillis
    }

    private val _until = MutableStateFlow(0L)
    /** Thời điểm hết Premium (ms); 0 = chưa có. */
    val until: StateFlow<Long> = _until.asStateFlow()

    private val _active = MutableStateFlow(false)
    val active: StateFlow<Boolean> = _active.asStateFlow()
    val isActive: Boolean get() = _active.value

    private var app: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun init(ctx: Context) {
        if (app != null) return
        val c = ctx.applicationContext
        app = c
        _until.value = prefs(c).getLong("until", 0L)
        recompute()
        // hết hạn giữa chừng → bật lại quảng cáo
        scope.launch { while (true) { delay(30_000); recompute() } }
    }

    /** Đặt hạn Premium (sau khi đổi điểm / kéo từ server / đăng xuất = 0). */
    fun setUntil(v: Long) {
        _until.value = v
        app?.let { prefs(it).edit().putLong("until", v).apply() }
        recompute()
    }

    private fun recompute() {
        // dùng giờ server (TrustedTime): chỉnh lùi giờ máy không kéo dài được Premium
        val v = _until.value > TrustedTime.now()
        if (v == _active.value && Admob.isShowAllAds == !v) return
        _active.value = v
        Admob.isShowAllAds = !v
        runCatching { if (v) AppOpenManager.getInstance().disableAppResume() else AppOpenManager.getInstance().enableAppResume() }
    }

    private fun prefs(c: Context) = c.getSharedPreferences("noads", Context.MODE_PRIVATE)
}
