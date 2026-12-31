package com.tqascend.sunnysillyworld.app.data

import com.tqascend.sunnysillyworld.app.model.Config
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** [id] = uid (Firebase) để tô sáng dòng của chính người chơi; [emoji] = avatar emoji. */
data class LeaderEntry(val name: String, val score: Int, val id: String? = null, val emoji: String? = null)

sealed interface Top3State {
    data object Loading : Top3State
    data class Loaded(val list: List<LeaderEntry>, val demo: Boolean) : Top3State
    data object Error : Top3State
}

@Singleton
class LeaderboardApi @Inject constructor(private val users: UserRepo) {

    /**
     * Nguồn bảng xếp hạng, theo thứ tự ưu tiên:
     *  1. Config.LEADERBOARD_URL (API riêng, nếu có)
     *  2. REST API của Firebase Realtime Database: GET <db>/scores.json?orderBy="total"&limitToLast=N
     *     (cần rules ".indexOn": ["total"] và scores cho đọc công khai, xem database.rules.json)
     *  3. Dữ liệu mẫu
     */
    fun url(limit: Int = 10): String? = com.tqascend.sunnysillyworld.app.model.Config.LEADERBOARD_URL.ifBlank { null }
        ?: users.databaseUrl?.let { "$it/${UserRepo.SCORES}.json?orderBy=%22total%22&limitToLast=$limit" }

    suspend fun top3(): Top3State = top(3)

    /** [limit] người có tổng điểm cao nhất, xếp giảm dần. */
    suspend fun top(limit: Int): Top3State = withContext(Dispatchers.IO) {
        val url = url(maxOf(limit, 10)) ?: return@withContext Top3State.Loaded(DEMO.take(limit), demo = true)
        runCatching {
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000; readTimeout = 8000
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
                val body = c.inputStream.bufferedReader().use { it.readText() }
                Top3State.Loaded(parse(body).sortedByDescending { it.score }.take(limit), demo = false)
            } finally { c.disconnect() }
        }.getOrElse { Top3State.Error }
    }

    private fun parse(body: String): List<LeaderEntry> {
        val trimmed = body.trim()
        if (trimmed == "null" || trimmed.isEmpty()) return emptyList()
        fun entry(o: JSONObject, id: String? = null) = LeaderEntry(
            o.optString("name", o.optString("username", "?")),
            o.optInt("total", o.optInt("score", o.optInt("points", 0))),
            id ?: o.optString("uid").ifBlank { null },
            o.optString("avatarEmoji").ifBlank { null }
        )
        if (trimmed.startsWith("[")) JSONArray(trimmed).let { a -> return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::entry) } }
        val o = JSONObject(trimmed)
        (o.optJSONArray("data") ?: o.optJSONArray("items"))?.let { a -> return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::entry) } }
        // Realtime Database: {"<uid>": {"name":..,"total":..}, ...}
        return o.keys().asSequence().mapNotNull { k -> o.optJSONObject(k)?.let { entry(it, k) } }.toList()
    }

    companion object {
        private val DEMO = listOf(LeaderEntry("Minh Anh", 1280), LeaderEntry("Bảo Ngọc", 960), LeaderEntry("Gia Huy", 745))
    }
}
