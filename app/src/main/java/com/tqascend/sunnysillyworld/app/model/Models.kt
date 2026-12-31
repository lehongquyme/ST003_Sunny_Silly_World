package com.tqascend.sunnysillyworld.app.model

import androidx.annotation.StringRes
import com.tqascend.sunnysillyworld.app.R

object Config {
    /**
     * API bảng xếp hạng khác (không bắt buộc). Để trống = dùng REST API của Firebase Realtime Database
     * (scores.json sắp theo tổng điểm); chưa cấu hình Firebase thì hiện dữ liệu mẫu.
     * Định dạng trả về: [{"name":"An","score":120}, ...], {"data":[...]} hoặc {"<uid>":{"name":..,"total":..}}.
     */
    const val LEADERBOARD_URL = ""
    /**
     * URL Realtime Database, vd. "https://<project>-default-rtdb.asia-southeast1.firebasedatabase.app".
     * Để trống = lấy từ google-services.json (chỉ có khi đã tạo Realtime Database TRƯỚC khi tải file đó).
     */
    const val RTDB_URL = "https://sunny-silly-world-default-rtdb.asia-southeast1.firebasedatabase.app"
    const val SHOOT_ROUND_SEC = 60
    /** Chế độ khách: mỗi trò được chơi thử chừng này phút (cộng dồn), hết thì phải đăng nhập / đăng ký để chơi tiếp. */
    const val GUEST_PLAY_MIN = 1
    /**
     * Web client ID cho đăng nhập Google (Firebase → Authentication → Sign-in method → Google → Web SDK configuration).
     * Để trống thì lấy tự động từ google-services.json (default_web_client_id).
     */
    const val GOOGLE_WEB_CLIENT_ID = ""

    /** Premium (không quảng cáo) đổi bằng điểm: số điểm cho 1 ngày / 7 ngày / 1 tháng. */
    const val NOADS_COST_DAY = 500
    const val NOADS_COST_WEEK = 3000
    const val NOADS_COST_MONTH = 12000

    /** Điểm danh mỗi ngày: số điểm được cộng. Mốc qua ngày theo giờ Việt Nam (UTC+7), server kiểm tra (xem rules "checkin"). */
    const val CHECKIN_POINTS = 10
    /** Chuỗi điểm danh liên tiếp: đủ [CHECKIN_STREAK_DAYS] ngày thì ngày cuối cộng thêm [CHECKIN_STREAK_BONUS] điểm, rồi bắt đầu chuỗi mới. */
    const val CHECKIN_STREAK_DAYS = 7
    const val CHECKIN_STREAK_BONUS = 20
    const val CHECKIN_TZ_OFFSET_MS = 7 * 3_600_000L
    /** Email nhận phản hồi / báo lỗi thanh toán của người dùng. */
    const val SUPPORT_EMAIL = "lehongquy.me@gmail.com"
    // TODO: thay bằng link chính sách bảo mật thật của app trước khi phát hành
    const val PRIVACY_URL = "https://sites.google.com/view/sunny-silly-world-policy/home"
}

data class Animal(val id: String, val emoji: String, @StringRes val nameRes: Int)

object Animals {
    val all = listOf(
        Animal("dog", "🐶", R.string.a_dog), Animal("cat", "🐱", R.string.a_cat), Animal("rabbit", "🐰", R.string.a_rabbit),
        Animal("panda", "🐼", R.string.a_panda), Animal("bear", "🐻", R.string.a_bear), Animal("fox", "🦊", R.string.a_fox),
        Animal("pig", "🐷", R.string.a_pig), Animal("frog", "🐸", R.string.a_frog), Animal("monkey", "🐵", R.string.a_monkey),
        Animal("tiger", "🐯", R.string.a_tiger), Animal("koala", "🐨", R.string.a_koala), Animal("chick", "🐥", R.string.a_chick)
    )
    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: all[0]
}
