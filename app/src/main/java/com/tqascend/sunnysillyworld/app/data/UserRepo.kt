package com.tqascend.sunnysillyworld.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.MutableData
import com.google.firebase.database.ServerValue
import com.google.firebase.database.Transaction
import com.google.firebase.database.ValueEventListener
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.model.Config
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Hồ sơ người dùng (Realtime Database: users/{uid}, chỉ chính chủ đọc/ghi). */
data class UserProfile(
    val uid: String,
    val email: String,
    val name: String = "",
    /** Emoji đại diện (vd. "🐶"); dùng khi không có ảnh. */
    val avatarEmoji: String? = null,
    /** Ảnh đại diện JPEG nhỏ (256px) dạng base64; ưu tiên hơn emoji. */
    val avatarPhoto: String? = null,
    /** Ngày sinh: epoch millis (UTC, 00:00). */
    val birthDate: Long? = null,
    /** "male" | "female" | "other" */
    val gender: String? = null,
    val phone: String? = null
)

/** Lỗi đã đổi sang chuỗi hiển thị cho người dùng. */
class UserException(@StringRes val messageRes: Int) : Exception()

/**
 * Tài khoản dùng Firebase (gói Free/Spark là đủ):
 *  - Auth email + mật khẩu: đăng nhập, đăng ký, quên mật khẩu.
 *  - Realtime Database:
 *      users/{uid}  : hồ sơ riêng tư (tên, avatar, ngày sinh, giới tính, SĐT)
 *      scores/{uid} : điểm công khai {name, avatarEmoji, total, bestShoot, bestCake, bestJump, updatedAt}
 *    Bảng xếp hạng đọc qua REST API: <db>/scores.json?orderBy="total"&limitToLast=N (xem LeaderboardApi).
 * Chưa có google-services.json thì [available] = false, mọi thao tác trả lỗi "chưa cấu hình".
 */
@Singleton
class UserRepo @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val scores: ScoreRepo
) {
    val available: Boolean get() = FirebaseApp.getApps(ctx).isNotEmpty()
    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** URL Realtime Database: ưu tiên Config.RTDB_URL, không có thì lấy từ google-services.json. */
    val databaseUrl: String?
        get() = if (!available) null
        else com.tqascend.sunnysillyworld.app.model.Config.RTDB_URL.ifBlank { FirebaseApp.getInstance().options.databaseUrl.orEmpty() }.trimEnd('/').ifBlank { null }

    private val db: DatabaseReference
        get() = (databaseUrl?.let { FirebaseDatabase.getInstance(it) } ?: FirebaseDatabase.getInstance()).reference

    /** Người dùng đang đăng nhập (null = chưa đăng nhập), cập nhật trực tiếp khi hồ sơ thay đổi. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val profile: StateFlow<UserProfile?> = authUid().flatMapLatest { uid -> if (uid == null) flowOf(null) else profileOf(uid) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** (Khai báo trước init: khối init dùng tới.) Tăng để buộc đồng bộ lại (đổi tài khoản, thử lại sau lỗi). */
    private val syncTick = MutableStateFlow(0)

    val isLoggedIn: Boolean get() = available && auth.currentUser != null

    /**
     * scores/{uid}/spent: điểm đổi Premium theo cách CŨ, chưa trừ vào total. App mới tự trừ vào total rồi đưa về 0
     * (xem pushScore); đổi Premium mới trừ thẳng vào total và cộng "redeemed".
     */
    val spent = MutableStateFlow(0)

    /** Điểm của tài khoản đang đăng nhập ĐÚNG như trên Firebase (scores/{uid}); null = chưa tải được. */
    val serverScore = MutableStateFlow<ScoreEntity?>(null)

    /**
     * Điểm để hiển thị ở Home / Premium — cùng nguồn với Bảng xếp hạng:
     *  - Đã đăng nhập: tổng điểm = total trên Firebase (+ điểm vừa chơi chưa kịp đẩy lên, thường = 0).
     *    Chưa tải được từ Firebase (mới đăng nhập / mất mạng) → [ready] = false, UI hiện "đang tải" thay vì số 0.
     *  - Chơi tạm: điểm trên máy.
     */
    data class Points(val score: ScoreEntity, val ready: Boolean) {
        /** Điểm đổi được Premium = đúng tổng điểm (đổi Premium trừ thẳng vào total). */
        val available: Int get() = score.total
    }

    val points: StateFlow<Points> by lazy {
        combine(profile, serverScore, scores.score, scores.pendingFlow) { p, srv, local, pend ->
            when {
                p == null -> Points(local, true)
                srv == null -> Points(local, false)
                else -> Points(
                    // pend > 0: bản trên máy = total server lúc trước + điểm chưa đẩy → lấy số lớn hơn
                    // (tránh cộng trùng trong tích tắc Firebase đã nhận điểm nhưng máy chưa trừ pending)
                    ScoreEntity(0, if (pend > 0) maxOf(srv.total, local.total) else srv.total,
                        maxOf(srv.bestShoot, local.bestShoot), maxOf(srv.bestCake, local.bestCake), maxOf(srv.bestJump, local.bestJump)),
                    true
                )
            }
        }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, Points(ScoreEntity(), false))
    }

    init {
        // báo ScoreRepo tài khoản hiện tại: đăng nhập → xoá điểm chơi tạm, đăng xuất → quay về chơi tạm
        scope.launch {
            authUid().distinctUntilChanged().collect { uid ->
                scores.setAccount(uid)
                spent.value = 0
                serverScore.value = null
                syncPremium(uid)
                loadCheckIn(uid)
                watchServer(uid)
                // vừa chuyển tài khoản xong → đồng bộ lại ngay (lượt trước có thể bị bỏ qua vì đang chuyển)
                lastSynced = null; syncTick.value++
            }
        }
        startScoreSync()
    }

    private fun authUid(): Flow<String?> = callbackFlow {
        if (!available) { trySend(null); awaitClose { }; return@callbackFlow }
        val l = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(l)
        awaitClose { auth.removeAuthStateListener(l) }
    }

    private fun profileOf(uid: String): Flow<UserProfile?> = callbackFlow {
        val user = auth.currentUser
        // hiện ngay thông tin cơ bản từ Auth trong lúc chờ Database
        trySend(UserProfile(uid, user?.email.orEmpty(), user?.displayName.orEmpty()))
        val ref = runCatching { db.child(USERS).child(uid) }.getOrNull()
        val l = object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) {
                if (!s.exists()) return
                trySend(
                    UserProfile(
                        uid = uid,
                        email = s.child("email").getValue(String::class.java) ?: auth.currentUser?.email.orEmpty(),
                        name = s.child("name").getValue(String::class.java).orEmpty(),
                        avatarEmoji = s.child("avatarEmoji").getValue(String::class.java),
                        avatarPhoto = s.child("avatarPhoto").getValue(String::class.java),
                        birthDate = s.child("birthDate").getValue(Long::class.java),
                        gender = s.child("gender").getValue(String::class.java),
                        phone = s.child("phone").getValue(String::class.java)
                    )
                )
            }
            override fun onCancelled(error: DatabaseError) = Unit
        }
        ref?.addValueEventListener(l)
        awaitClose { ref?.removeEventListener(l) }
    }

    suspend fun signIn(email: String, password: String): Result<Unit> = call {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun signUp(name: String, email: String, password: String): Result<Unit> = call {
        val user = auth.createUserWithEmailAndPassword(email.trim(), password).await().user ?: throw UserException(R.string.err_unknown)
        user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()).await()
        db.child(USERS).child(user.uid).updateChildren(
            mapOf("name" to name.trim(), "email" to user.email, "createdAt" to ServerValue.TIMESTAMP)
        ).await()
    }

    /**
     * Đăng nhập Google (Credential Manager) rồi đổi sang Firebase Auth. [activity] phải là Activity đang mở.
     * Người dùng tự đóng hộp chọn tài khoản → lỗi [CANCELLED] (không cần báo).
     * Lần đầu đăng nhập: tạo hồ sơ users/{uid} với tên + email của tài khoản Google.
     */
    /** true nếu tài khoản Google vừa đăng nhập là tài khoản MỚI (lần đầu vào app). Đọc sau [signInWithGoogle]. */
    var lastGoogleWasNew = false
        private set

    suspend fun signInWithGoogle(activity: Context): Result<Unit> = call {
        lastGoogleWasNew = false
        val clientId = webClientId() ?: throw UserException(R.string.err_google_not_configured)
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
            .build()
        val cred = try {
            CredentialManager.create(activity).getCredential(activity, request).credential
        } catch (e: GetCredentialCancellationException) {
            throw UserException(CANCELLED)
        } catch (e: GetCredentialException) {
            throw UserException(R.string.err_google_failed)
        }
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
            throw UserException(R.string.err_google_failed)
        val google = GoogleIdTokenCredential.createFrom(cred.data)
        val result = auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await()
        val user = result.user ?: throw UserException(R.string.err_unknown)
        // tài khoản mới, hoặc đã có trong Auth nhưng chưa có hồ sơ → coi như mới (cần điền hồ sơ)
        val hasProfile = runCatching { db.child(USERS).child(user.uid).child("name").get().await().exists() }.getOrDefault(true)
        lastGoogleWasNew = result.additionalUserInfo?.isNewUser == true || !hasProfile
        if (lastGoogleWasNew) {
            val name = (user.displayName ?: google.displayName).orEmpty().take(40)
            db.child(USERS).child(user.uid).updateChildren(
                mapOf("name" to name, "email" to user.email, "createdAt" to ServerValue.TIMESTAMP)
            ).await()
        }
    }

    /** OAuth Web client ID do plugin google-services sinh ra (chỉ có khi đã bật Google sign-in và tải lại google-services.json). */
    private fun webClientId(): String? {
        com.tqascend.sunnysillyworld.app.model.Config.GOOGLE_WEB_CLIENT_ID.takeIf { it.isNotBlank() }?.let { return it }
        val id = ctx.resources.getIdentifier("default_web_client_id", "string", ctx.packageName)
        return if (id == 0) null else ctx.getString(id).ifBlank { null }
    }

    /** Xác thực lại trước khi yêu cầu máy chủ xóa tài khoản và dữ liệu liên quan. */
    val deletionNeedsPassword: Boolean
        get() = available && auth.currentUser?.providerData?.any { it.providerId == "password" } == true

    suspend fun deleteAccount(activity: Context, password: String): Result<Unit> = call {
        val user = auth.currentUser ?: throw UserException(R.string.err_unknown)
        val credential = if (deletionNeedsPassword) {
            val email = user.email ?: throw UserException(R.string.err_unknown)
            com.google.firebase.auth.EmailAuthProvider.getCredential(email, password)
        } else {
            val clientId = webClientId() ?: throw UserException(R.string.err_google_not_configured)
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build()).build()
            val selected = try {
                CredentialManager.create(activity).getCredential(activity, request).credential
            } catch (e: GetCredentialCancellationException) {
                throw UserException(CANCELLED)
            } catch (e: GetCredentialException) {
                throw UserException(R.string.err_google_failed)
            }
            if (selected !is CustomCredential || selected.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
                throw UserException(R.string.err_google_failed)
            val google = GoogleIdTokenCredential.createFrom(selected.data)
            GoogleAuthProvider.getCredential(google.idToken, null)
        }
        user.reauthenticate(credential).await()
        user.getIdToken(true).await()
        try {
            com.google.firebase.functions.FirebaseFunctions.getInstance()
                .getHttpsCallable("deleteSunnyAccount").call().await()
        } catch (e: com.google.firebase.functions.FirebaseFunctionsException) {
            // Cloud Function chưa được deploy → tự xoá dữ liệu của mình rồi xoá tài khoản Auth ngay trên máy.
            if (e.code != com.google.firebase.functions.FirebaseFunctionsException.Code.NOT_FOUND) throw e
            val uid = user.uid
            db.updateChildren(
                listOf(USERS, SCORES, PREMIUM, CHECKIN).associate { "$it/$uid" to null }
            ).await()
            user.delete().await()
        }
        auth.signOut()
        lastSynced = null
        scores.reset()
        runCatching { CredentialManager.create(activity).clearCredentialState(androidx.credentials.ClearCredentialStateRequest()) }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> = call {
        auth.sendPasswordResetEmail(email.trim()).await()
    }

    suspend fun save(p: UserProfile): Result<Unit> = call {
        val user = auth.currentUser ?: throw UserException(R.string.err_unknown)
        val name = p.name.trim()
        // updateChildren với giá trị null = xoá trường đó
        db.child(USERS).child(user.uid).updateChildren(
            mapOf(
                "name" to name, "email" to user.email,
                "avatarEmoji" to p.avatarEmoji, "avatarPhoto" to p.avatarPhoto,
                "birthDate" to p.birthDate, "gender" to p.gender, "phone" to p.phone?.trim()?.ifEmpty { null },
                "updatedAt" to ServerValue.TIMESTAMP
            )
        ).await()
        if (user.displayName != name) user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build()).await()
    }

    fun signOut() {
        if (!available) return
        auth.signOut()
        // điểm trên máy là của tài khoản vừa thoát → xoá bản sao (server vẫn giữ nguyên)
        lastSynced = null
        scope.launch(Dispatchers.IO) { scores.resetIfSignedOut() }
        // quên tài khoản Google đã chọn để lần sau hiện lại danh sách tài khoản
        scope.launch { runCatching { CredentialManager.create(ctx).clearCredentialState(androidx.credentials.ClearCredentialStateRequest()) } }
    }

    // ── Đồng bộ điểm ───────────────────────────────────────────────────────────
    private data class SyncKey(val uid: String, val name: String, val emoji: String?, val score: ScoreEntity)


    /** Thời điểm đẩy điểm lên server thành công gần nhất (Home dựa vào đây để tải lại bảng xếp hạng). */
    val syncedAt = MutableStateFlow(0L)

    private fun retryLater() { scope.launch { kotlinx.coroutines.delay(10_000); syncTick.value++ } }

    /** Bản ghi đã đồng bộ gần nhất (để không ghi lên server khi không có gì mới). */
    @Volatile private var lastSynced: SyncKey? = null

    /**
     * Đang đăng nhập thì đồng bộ scores/{uid} theo kiểu CỘNG DỒN:
     *  total trên server + điểm chơi được chưa đẩy (cả điểm lúc chơi khách); kỷ lục từng game lấy số lớn hơn.
     * Đẩy xong thì bản sao trên máy = điểm server (đăng nhập máy mới cũng kéo được điểm về).
     */
    @OptIn(FlowPreview::class)
    private fun startScoreSync() {
        scope.launch {
            combine(profile, scores.score, syncTick) { p, s, t -> p?.let { SyncKey(it.uid, it.name, it.avatarEmoji, s) to t } }
                .distinctUntilChanged()
                .debounce(1500)
                // collectLatest + timeout: 1 lần đẩy bị treo (mạng / đổi tài khoản giữa chừng) không chặn các lần sau
                .collectLatest { pair ->
                    val key = pair?.first ?: return@collectLatest
                    try {
                        kotlinx.coroutines.withTimeout(20_000) { pushScore(key) }
                    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                        android.util.Log.w("ScoreSync", "push timeout", e); retryLater()
                    } catch (e: CancellationException) { throw e
                    } catch (e: Exception) {
                        android.util.Log.w("ScoreSync", "push failed", e); retryLater()
                    }
                }
        }
    }

    private suspend fun pushScore(k: SyncKey) {
        if (!available || auth.currentUser?.uid != k.uid) return
        // ScoreRepo chưa chuyển sang tài khoản này (đang chuyển) → đợi lượt sau
        if (scores.owner != k.uid) { android.util.Log.d("ScoreSync", "owner chưa chuyển, bỏ qua"); return }
        val delta = scores.pending
        val migrate = serverScore.value?.let { spent.value in 1..it.total } == true
        if (delta == 0 && lastSynced == k && !migrate) return
        val ref = db.child(SCORES).child(k.uid)
        val snap = suspendCancellableCoroutine<DataSnapshot?> { cont ->
            ref.runTransaction(object : Transaction.Handler {
                override fun doTransaction(d: MutableData): Transaction.Result {
                    // vừa đổi tài khoản, bộ nhớ đệm chưa có dữ liệu và không có điểm mới → không ghi gì:
                    // nếu ghi tạm total = 0 thì listener nhận ngay số 0 đó và Home/Premium hiện 0
                    if (d.value == null && delta == 0) return Transaction.success(d)
                    fun cur(field: String) = num(d.child(field).value)
                    // điểm trên máy lúc này chỉ là của tài khoản này (điểm chơi tạm đã bị xoá khi đăng nhập)
                    fun best(field: String, local: Int) = maxOf(cur(field), local)
                    // "spent" > 0 = điểm đổi Premium theo cách CŨ (bản app cũ chưa trừ vào total) → trừ vào total bây giờ,
                    // chuyển sang "redeemed". spent > total là dữ liệu sai (vd. sửa tay nhầm) → giữ nguyên, không trừ.
                    val total = cur("total") + delta
                    val oldSpent = cur("spent")
                    val move = if (oldSpent in 1..total) oldSpent else 0
                    d.value = mapOf(
                        "name" to k.name.ifBlank { "?" }.take(40),
                        "avatarEmoji" to k.emoji,
                        "total" to total - move,
                        "spent" to oldSpent - move,
                        "redeemed" to cur("redeemed") + move,   // tổng điểm đã đổi Premium (chỉ để thống kê)
                        "bestShoot" to best("bestShoot", k.score.bestShoot),
                        "bestCake" to best("bestCake", k.score.bestCake),
                        "bestJump" to best("bestJump", k.score.bestJump),
                        "updatedAt" to System.currentTimeMillis()
                    )
                    return Transaction.success(d)
                }
                override fun onComplete(error: DatabaseError?, committed: Boolean, snap: DataSnapshot?) {
                    if (error != null) cont.resumeWithException(error.toException())
                    else cont.resume(if (committed) snap else null)
                }
            })
        } ?: return
        // server chưa có bản ghi của tài khoản này (và không có gì để đẩy) → giữ nguyên, chờ listener / lần chơi sau
        if (!snap.exists()) { lastSynced = k; return }
        fun v(f: String) = num(snap.child(f).value)
        val server = ScoreEntity(0, v("total"), v("bestShoot"), v("bestCake"), v("bestJump"))
        withContext(Dispatchers.IO) { scores.applyServer(k.uid, server, delta) }
        serverScore.value = server
        lastSynced = k.copy(score = server.copy(total = server.total + scores.pending))
        spent.value = v("spent")
        syncedAt.value = System.currentTimeMillis()
    }

    // ── Lắng nghe server realtime: sửa trên Firebase console / máy khác → app cập nhật ngay ──
    private var watched: List<Pair<DatabaseReference, ValueEventListener>> = emptyList()

    private fun watchServer(uid: String?) {
        watched.forEach { (r, l) -> r.removeEventListener(l) }
        watched = emptyList()
        if (uid == null || !available) return
        fun listen(r: DatabaseReference, onData: (DataSnapshot) -> Unit) = r to object : ValueEventListener {
            override fun onDataChange(s: DataSnapshot) { if (auth.currentUser?.uid == uid) onData(s) }
            override fun onCancelled(e: DatabaseError) { android.util.Log.w("ScoreSync", "watch ${r.key}", e.toException()) }
        }.also { r.addValueEventListener(it) }
        watched = listOf(
            listen(db.child(SCORES).child(uid)) { s ->
                // tài khoản mới chưa có điểm trên Firebase → điểm thật là 0 (đã tải xong)
                if (!s.exists()) { spent.value = 0; serverScore.value = ScoreEntity(); return@listen }
                fun v(f: String) = num(s.child(f).value)
                spent.value = v("spent")
                // còn điểm đổi Premium kiểu cũ chưa trừ vào total → đồng bộ lại để trừ (xem pushScore)
                if (v("spent") in 1..v("total")) { lastSynced = null; syncTick.value++ }
                val server = ScoreEntity(0, v("total"), v("bestShoot"), v("bestCake"), v("bestJump"))
                serverScore.value = server
                scope.launch(Dispatchers.IO) { scores.applyRemote(uid, server) }
            },
            listen(db.child(PREMIUM).child(uid).child("until")) { s ->
                com.tqascend.sunnysillyworld.app.util.NoAds.setUntil((s.value as? Number)?.toLong() ?: 0L)
            },
            listen(db.child(CHECKIN).child(uid)) { s ->
                checkInDay.value = (s.child("day").value as? Number)?.toLong() ?: -1L
                checkInStreak.value = (s.child("streak").value as? Number)?.toInt() ?: 0
            }
        )
    }

    // ── Điểm danh mỗi ngày ─────────────────────────────────────────────────────
    sealed interface CheckInResult {
        /** [points] = điểm được cộng (10, hoặc 30 ở ngày thứ 7); [streak] = ngày thứ mấy trong chuỗi (1..7). */
        data class Ok(val points: Int, val streak: Int) : CheckInResult
        data object Already : CheckInResult
        data object NeedNetwork : CheckInResult
        data object Failed : CheckInResult
    }

    /** Ngày điểm danh gần nhất (TrustedTime.dayIndex); -1 = chưa từng. Đã điểm danh hôm nay khi = dayIndex(). */
    val checkInDay = MutableStateFlow(-1L)
    /** Ngày thứ mấy trong chuỗi 7 ngày ở lần điểm danh gần nhất (0 = chưa có). */
    val checkInStreak = MutableStateFlow(0)
    private val guestPrefs get() = ctx.getSharedPreferences("checkin_guest", Context.MODE_PRIVATE)

    private fun loadCheckIn(uid: String?) {
        if (uid == null || !available) {
            checkInDay.value = guestPrefs.getLong("day", -1L); checkInStreak.value = guestPrefs.getInt("streak", 0); return
        }
        checkInDay.value = -1L; checkInStreak.value = 0
        scope.launch {
            runCatching { db.child(CHECKIN).child(uid).get().await() }.getOrNull()?.let { s ->
                (s.child("day").value as? Number)?.toLong()?.let { checkInDay.value = it }
                checkInStreak.value = (s.child("streak").value as? Number)?.toInt() ?: 0
            }
        }
    }

    /**
     * Điểm danh hôm nay: +[Config.CHECKIN_POINTS] điểm, mỗi ngày 1 lần.
     * Ngày tính theo GIỜ SERVER (TrustedTime), không theo giờ máy → chỉnh giờ hệ thống không điểm danh thêm được.
     * Đã đăng nhập: ghi checkin/{uid} {day, at = giờ server}; rules kiểm tra day đúng là "hôm nay" theo giờ server
     * và lớn hơn lần trước → server từ chối nếu gian lận. Chơi tạm: lưu trên máy (vẫn dùng giờ server).
     */
    suspend fun checkIn(): CheckInResult {
        val time = com.tqascend.sunnysillyworld.app.util.TrustedTime
        if (!time.synced) return CheckInResult.NeedNetwork
        val today = time.dayIndex()
        if (checkInDay.value >= today) return CheckInResult.Already
        val uid = if (available) auth.currentUser?.uid else null
        // chuỗi: hôm qua có điểm danh → nối tiếp (sau ngày 7 quay về ngày 1); bỏ lỡ 1 ngày → bắt đầu lại từ ngày 1
        fun next(lastDay: Long, lastStreak: Int) =
            if (lastDay == today - 1 && lastStreak > 0) lastStreak % Config.CHECKIN_STREAK_DAYS + 1 else 1
        val streak: Int
        if (uid == null) {
            streak = next(guestPrefs.getLong("day", -1L), guestPrefs.getInt("streak", 0))
            guestPrefs.edit().putLong("day", today).putInt("streak", streak).apply()
        } else {
            val ref = db.child(CHECKIN).child(uid)
            val snap = runCatching { ref.get().await() }.getOrElse { return CheckInResult.NeedNetwork }
            val last = (snap.child("day").value as? Number)?.toLong() ?: -1L
            if (last >= today) { checkInDay.value = last; return CheckInResult.Already }
            val count = (snap.child("count").value as? Number)?.toInt() ?: 0
            streak = next(last, (snap.child("streak").value as? Number)?.toInt() ?: 0)
            val ok = runCatching {
                kotlinx.coroutines.withTimeout(15_000) {
                    ref.setValue(mapOf("day" to today, "at" to ServerValue.TIMESTAMP, "count" to count + 1,
                        "streak" to streak, "deviceTime" to System.currentTimeMillis())).await()
                }
            }.onFailure { android.util.Log.w("CheckIn", "write", it) }.isSuccess
            // server từ chối (sai ngày theo giờ server / đã điểm danh / sai chuỗi) → không cộng điểm
            if (!ok) return CheckInResult.Failed
        }
        val points = Config.CHECKIN_POINTS + if (streak == Config.CHECKIN_STREAK_DAYS) Config.CHECKIN_STREAK_BONUS else 0
        checkInDay.value = today
        checkInStreak.value = streak
        scores.add(points)
        return CheckInResult.Ok(points, streak)
    }

    // ── Premium đổi bằng điểm ──────────────────────────────────────────────────
    sealed interface RedeemResult {
        data class Ok(val until: Long) : RedeemResult
        data object NotLoggedIn : RedeemResult
        data class NotEnough(val have: Int) : RedeemResult
        data object Failed : RedeemResult
    }

    /** Đăng nhập → kéo hạn Premium của tài khoản về máy; đăng xuất → bỏ Premium trên máy. */
    private fun syncPremium(uid: String?) {
        if (uid == null || !available) { com.tqascend.sunnysillyworld.app.util.NoAds.setUntil(0); return }
        scope.launch {
            runCatching {
                val v = (db.child(PREMIUM).child(uid).child("until").get().await().value as? Number)?.toLong() ?: 0L
                com.tqascend.sunnysillyworld.app.util.NoAds.setUntil(v)
            }
        }
    }

    /**
     * Đổi điểm lấy Premium gói [pack]: TRỪ THẲNG vào scores/{uid}/total (và cộng "redeemed") trong 1 transaction —
     * chỉ trừ khi đủ điểm — rồi cộng dồn hạn Premium và ghi premium/{uid} (until + lịch sử kèm giờ trên máy).
     * Sau khi đổi, Home / Premium / Bảng xếp hạng cùng hiện số điểm còn lại.
     */
    suspend fun redeemNoAds(pack: com.tqascend.sunnysillyworld.app.util.NoAds.Pack): RedeemResult {
        if (!available) return RedeemResult.Failed
        val uid = auth.currentUser?.uid ?: return RedeemResult.NotLoggedIn
        if (scores.owner != uid) return RedeemResult.Failed
        // điểm vừa chơi chưa lên Firebase → đẩy lên trước (chờ tối đa 10 giây) để trừ trên đúng tổng điểm
        if (scores.pending > 0) {
            lastSynced = null; syncTick.value++
            kotlinx.coroutines.withTimeoutOrNull(10_000) { scores.pendingFlow.first { it == 0 } }
            if (scores.pending > 0) return RedeemResult.Failed
        }
        var have = 0
        var applied = false
        val ref = db.child(SCORES).child(uid)
        val committed = runCatching {
            kotlinx.coroutines.withTimeout(20_000) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    ref.runTransaction(object : Transaction.Handler {
                        override fun doTransaction(d: MutableData): Transaction.Result {
                            val total = num(d.child("total").value)
                            have = total
                            applied = false
                            // bộ nhớ đệm chưa có dữ liệu → trả nguyên trạng để Firebase chạy lại với dữ liệu thật từ server
                            if (d.value == null) return Transaction.success(d)
                            if (have < pack.cost) return Transaction.abort()
                            applied = true
                            d.child("total").value = total - pack.cost
                            d.child("redeemed").value = num(d.child("redeemed").value) + pack.cost
                            d.child("updatedAt").value = System.currentTimeMillis()
                            return Transaction.success(d)
                        }
                        override fun onComplete(error: DatabaseError?, ok: Boolean, snap: DataSnapshot?) {
                            if (error != null) cont.resumeWithException(error.toException())
                            else {
                                if (snap != null && snap.exists()) {
                                    fun v(f: String) = num(snap.child(f).value)
                                    serverScore.value = ScoreEntity(0, v("total"), v("bestShoot"), v("bestCake"), v("bestJump"))
                                }
                                cont.resume(ok && applied)
                            }
                        }
                    })
                }
            }
        }.getOrElse { android.util.Log.w("Premium", "redeem", it); return RedeemResult.Failed }
        if (!committed) return RedeemResult.NotEnough(have.coerceAtLeast(0))

        // cộng dồn hạn: còn hạn thì nối tiếp, hết hạn thì tính từ bây giờ (giờ server, không theo giờ máy)
        val now = com.tqascend.sunnysillyworld.app.util.TrustedTime.now()
        val serverUntil = runCatching { (db.child(PREMIUM).child(uid).child("until").get().await().value as? Number)?.toLong() }.getOrNull() ?: 0L
        val start = maxOf(now, serverUntil, com.tqascend.sunnysillyworld.app.util.NoAds.until.value)
        val end = pack.extend(start)
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
        com.tqascend.sunnysillyworld.app.util.NoAds.setUntil(end)
        runCatching {
            val p = db.child(PREMIUM).child(uid)
            p.updateChildren(mapOf("until" to end, "updatedAt" to ServerValue.TIMESTAMP)).await()
            p.child("history").push().setValue(mapOf(
                "pack" to pack.id,
                "cost" to pack.cost,
                // thời gian đổi theo đồng hồ trên thiết bị
                "deviceTime" to System.currentTimeMillis(),
                "deviceTimeText" to fmt.format(System.currentTimeMillis()),
                // giờ theo server (đáng tin) — lệch nhiều so với deviceTime = máy bị chỉnh giờ
                "trustedTime" to now,
                "timeZone" to java.util.TimeZone.getDefault().id,
                // thời gian Premium (không quảng cáo)
                "noAdsStart" to start,
                "noAdsEnd" to end,
                "noAdsStartText" to fmt.format(start),
                "noAdsEndText" to fmt.format(end),
                "createdAt" to ServerValue.TIMESTAMP
            )).await()
        }.onFailure { android.util.Log.w("Premium", "save premium", it) }
        return RedeemResult.Ok(end)
    }

    private suspend fun call(block: suspend () -> Unit): Result<Unit> {
        if (!available) return Result.failure(UserException(R.string.err_not_configured))
        return try { block(); Result.success(Unit) }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            android.util.Log.w("UserRepo", "call failed", e)
            Result.failure(UserException(errorRes(e)))
        }
    }

    companion object {
        private const val USERS = "users"

        /** Đọc số từ Realtime Database: chấp nhận Long/Double và cả chuỗi số (vd. sửa tay trên console thành "1500"). */
        fun num(v: Any?): Int = when (v) {
            is Number -> v.toLong().coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
            is String -> v.trim().toDoubleOrNull()?.toLong()?.coerceIn(0, Int.MAX_VALUE.toLong())?.toInt() ?: 0
            else -> 0
        }
        const val SCORES = "scores"
        const val PREMIUM = "premium"
        const val CHECKIN = "checkin"
        /** messageRes của lỗi "người dùng tự huỷ" (không hiện thông báo). */
        const val CANCELLED = 0

        @StringRes
        fun errorRes(e: Throwable): Int = when (e) {
            is UserException -> e.messageRes
            is FirebaseNetworkException -> R.string.err_network
            is com.google.firebase.functions.FirebaseFunctionsException -> when (e.code) {
                com.google.firebase.functions.FirebaseFunctionsException.Code.UNAVAILABLE,
                com.google.firebase.functions.FirebaseFunctionsException.Code.NOT_FOUND -> R.string.acc_delete_unavailable
                com.google.firebase.functions.FirebaseFunctionsException.Code.FAILED_PRECONDITION -> R.string.acc_delete_reauthenticate
                else -> R.string.err_unknown
            }
            is FirebaseTooManyRequestsException -> R.string.err_too_many
            is FirebaseAuthException -> when (e.errorCode) {
                "ERROR_INVALID_EMAIL" -> R.string.err_email_invalid
                "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_CREDENTIAL" -> R.string.err_wrong_credentials
                "ERROR_EMAIL_ALREADY_IN_USE" -> R.string.err_email_in_use
                "ERROR_WEAK_PASSWORD" -> R.string.err_weak_password
                "ERROR_USER_DISABLED" -> R.string.err_user_disabled
                "ERROR_TOO_MANY_REQUESTS" -> R.string.err_too_many
                else -> R.string.err_unknown
            }
            else -> R.string.err_unknown
        }

        /** Ảnh đại diện → JPEG 256px base64 (nhỏ, lưu thẳng trong Database, không cần Firebase Storage). */
        suspend fun encodeAvatar(img: ImageBitmap): String = withContext(Dispatchers.Default) {
            val src = img.asAndroidBitmap()
            val bmp = if (src.width > 256) Bitmap.createScaledBitmap(src, 256, 256, true) else src
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }

        fun decodeAvatar(b64: String): ImageBitmap? = runCatching {
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
}
