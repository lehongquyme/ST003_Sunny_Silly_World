package com.tqascend.sunnysillyworld.app.data

import android.content.Context
import androidx.room.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** 1 dòng duy nhất: tổng điểm chung của cả 3 game + kỷ lục từng game. */
@Entity(tableName = "score")
data class ScoreEntity(
    @PrimaryKey val id: Int = 0,
    val total: Int = 0,
    val bestShoot: Int = 0,
    val bestCake: Int = 0,
    val bestJump: Int = 0
)

@Dao
interface ScoreDao {
    @Query("SELECT * FROM score WHERE id = 0") fun observe(): Flow<ScoreEntity?>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun ensure(e: ScoreEntity)
    @Query("UPDATE score SET total = total + :n WHERE id = 0") suspend fun addTotal(n: Int)
    @Query("UPDATE score SET bestShoot = MAX(bestShoot, :v) WHERE id = 0") suspend fun bestShoot(v: Int)
    @Query("UPDATE score SET bestCake = MAX(bestCake, :v) WHERE id = 0") suspend fun bestCake(v: Int)
    @Query("UPDATE score SET bestJump = MAX(bestJump, :v) WHERE id = 0") suspend fun bestJump(v: Int)
    /** Ghi đè cả dòng (dùng khi kéo điểm từ server về, hoặc xoá điểm khi đăng xuất). */
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(e: ScoreEntity)
}

@Database(entities = [ScoreEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun scoreDao(): ScoreDao
}

enum class Game { SHOOT, CAKE, JUMP }

/**
 * Điểm trên máy = bản sao điểm của tài khoản đang đăng nhập (hoặc của khách).
 *  - [pending]: điểm tổng đã chơi được nhưng CHƯA cộng lên server (cả lúc chơi khách); đẩy xong thì trừ đi.
 *  - [owner]: uid của tài khoản đang giữ bản sao này (null = khách).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ScoreRepo @Inject constructor(private val dao: ScoreDao, @ApplicationContext ctx: Context) {
    private val prefs = ctx.getSharedPreferences("score_sync", Context.MODE_PRIVATE)
    /** Điểm CHƠI TẠM (chưa đăng nhập): để riêng trong SharedPreferences, đăng nhập là xoá sạch. */
    private val guestPrefs = ctx.getSharedPreferences("guest_score", Context.MODE_PRIVATE)
    private val guest = MutableStateFlow(readGuest())
    private val lock = Mutex()
    val pending: Int get() = prefs.getInt(K_PENDING, 0)
    private val _pending = MutableStateFlow(prefs.getInt(K_PENDING, 0))
    /** [pending] dạng Flow: điểm vừa chơi được, chưa kịp cộng lên Firebase (thường chỉ vài giây). */
    val pendingFlow: kotlinx.coroutines.flow.StateFlow<Int> = _pending
    val owner: String? get() = prefs.getString(K_OWNER, null)

    /** uid tài khoản đang đăng nhập; null = đang chơi tạm. UserRepo cập nhật qua [setAccount]. */
    private val account = MutableStateFlow(runCatching {
        if (com.google.firebase.FirebaseApp.getApps(ctx).isEmpty()) null
        else com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
    }.getOrNull())

    /** Điểm đang hiển thị: chơi tạm → điểm tạm; đã đăng nhập → bản sao điểm của tài khoản. */
    val score: Flow<ScoreEntity> = account.flatMapLatest { uid ->
        if (uid == null) guest else dao.observe().map { it ?: ScoreEntity() }
    }

    private fun readGuest() = ScoreEntity(0, guestPrefs.getInt("total", 0), guestPrefs.getInt("bestShoot", 0),
        guestPrefs.getInt("bestCake", 0), guestPrefs.getInt("bestJump", 0))

    private fun writeGuest(e: ScoreEntity) {
        guestPrefs.edit().putInt("total", e.total).putInt("bestShoot", e.bestShoot)
            .putInt("bestCake", e.bestCake).putInt("bestJump", e.bestJump).apply()
        guest.value = e
    }

    /**
     * Đổi tài khoản đang đăng nhập. Đăng nhập → xoá sạch điểm chơi tạm (không cộng vào tài khoản);
     * máy đang giữ điểm của tài khoản khác → bỏ bản sao đó để kéo điểm mới từ server.
     */
    suspend fun setAccount(uid: String?) = lock.withLock {
        if (uid != null) {
            guestPrefs.edit().clear().apply(); guest.value = ScoreEntity()
            if (owner != uid) {
                dao.put(ScoreEntity())
                prefs.edit().remove(K_PENDING).putString(K_OWNER, uid).commit().also { _pending.value = pending }
            }
        }
        account.value = uid
    }

    /** Ghi điểm ở scope riêng của app: thoát màn chơi giữa chừng vẫn không mất điểm. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    fun addAsync(n: Int) { if (n > 0) scope.launch { add(n) } }
    fun recordBestAsync(game: Game, v: Int) { scope.launch { recordBest(game, v) } }

    /** Cộng dồn vào tổng điểm chung. */
    suspend fun add(n: Int) {
        if (n <= 0) return
        lock.withLock {
            if (account.value == null) { writeGuest(guest.value.let { it.copy(total = it.total + n) }); return@withLock }
            dao.ensure(ScoreEntity())
            dao.addTotal(n)
            prefs.edit().putInt(K_PENDING, pending + n).commit().also { _pending.value = pending }
        }
    }

    /**
     * Server đã nhận [pushed] điểm và giờ có [server]: lưu bản sao về máy cho tài khoản [uid].
     * Điểm chơi thêm trong lúc đang đẩy (pending > pushed) vẫn được giữ lại để lần sau đẩy tiếp.
     */
    suspend fun applyServer(uid: String, server: ScoreEntity, pushed: Int) = lock.withLock {
        val left = (pending - pushed).coerceAtLeast(0)
        val cur = dao.observe().first() ?: ScoreEntity()
        dao.put(server.copy(
            id = 0, total = server.total + left,
            bestShoot = maxOf(server.bestShoot, cur.bestShoot.takeIf { owner == uid } ?: 0),
            bestCake = maxOf(server.bestCake, cur.bestCake.takeIf { owner == uid } ?: 0),
            bestJump = maxOf(server.bestJump, cur.bestJump.takeIf { owner == uid } ?: 0)
        ))
        prefs.edit().putInt(K_PENDING, left).putString(K_OWNER, uid).commit().also { _pending.value = pending }
    }

    /**
     * Server đổi điểm (vd. sửa tay trên Firebase console, chơi trên máy khác) → cập nhật bản trên máy:
     * tổng = tổng server + điểm chưa đẩy. Chỉ áp dụng khi máy đang giữ điểm của đúng tài khoản [uid].
     */
    suspend fun applyRemote(uid: String, server: ScoreEntity) = lock.withLock {
        if (account.value != uid) return@withLock
        if (owner != uid) {
            // đang đăng nhập [uid] nhưng bản sao trên máy không thuộc tài khoản này (vd. reset() chạy trễ sau khi
            // đổi tài khoản) → lấy nguyên điểm server, nếu không Home/Premium sẽ kẹt ở 0 và không bao giờ đồng bộ
            dao.put(server.copy(id = 0))
            prefs.edit().remove(K_PENDING).putString(K_OWNER, uid).commit().also { _pending.value = pending }
            return@withLock
        }
        val cur = dao.observe().first() ?: ScoreEntity()
        val next = ScoreEntity(0, server.total + pending,
            maxOf(server.bestShoot, cur.bestShoot), maxOf(server.bestCake, cur.bestCake), maxOf(server.bestJump, cur.bestJump))
        if (next != cur) dao.put(next)
    }

    /** Xoá bản sao điểm trên máy (đăng xuất / máy đang giữ điểm của tài khoản khác). Điểm trên server không đổi. */
    suspend fun reset() = lock.withLock {
        dao.put(ScoreEntity())
        prefs.edit().remove(K_PENDING).remove(K_OWNER).commit().also { _pending.value = pending }
    }

    /**
     * Như [reset] nhưng chỉ khi vẫn đang đăng xuất: đăng xuất rồi đăng nhập lại ngay (đổi tài khoản)
     * thì không được xoá mất bản sao + owner của tài khoản MỚI.
     */
    suspend fun resetIfSignedOut() = lock.withLock {
        if (account.value != null) return@withLock
        dao.put(ScoreEntity())
        prefs.edit().remove(K_PENDING).remove(K_OWNER).commit().also { _pending.value = pending }
    }

    private companion object {
        const val K_PENDING = "pending_total"
        const val K_OWNER = "owner_uid"
    }

    suspend fun recordBest(game: Game, v: Int) {
        if (account.value == null) {
            lock.withLock {
                val g = guest.value
                writeGuest(when (game) {
                    Game.SHOOT -> g.copy(bestShoot = maxOf(g.bestShoot, v))
                    Game.CAKE -> g.copy(bestCake = maxOf(g.bestCake, v))
                    Game.JUMP -> g.copy(bestJump = maxOf(g.bestJump, v))
                })
            }
            return
        }
        lock.withLock {
            dao.ensure(ScoreEntity())
            when (game) {
                Game.SHOOT -> dao.bestShoot(v)
                Game.CAKE -> dao.bestCake(v)
                Game.JUMP -> dao.bestJump(v)
            }
        }
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DbModule {
    @Provides @Singleton
    fun db(@ApplicationContext c: Context): AppDatabase =
        Room.databaseBuilder(c, AppDatabase::class.java, "funplay.db").build()
    @Provides fun scoreDao(db: AppDatabase) = db.scoreDao()
}
