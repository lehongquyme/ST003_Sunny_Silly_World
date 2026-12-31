package com.tqascend.sunnysillyworld.app.ui.base

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Resources
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.text.TextUtils
import android.view.View
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.LayoutRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.LoadAdError
import com.leking.ads.callback.InterCallback
import com.leking.ads.callback.RewardCallback
import com.leking.ads.util.AdsUtils
import com.google.android.gms.ads.rewarded.RewardItem
import androidx.activity.result.contract.ActivityResultContracts
import android.app.AlertDialog
import com.tqascend.sunnysillyworld.app.ui.ads.FallbackVideoActivity
import com.leking.ads.util.Admob
import com.tqascend.sunnysillyworld.app.R
import java.util.concurrent.atomic.AtomicBoolean
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tqascend.sunnysillyworld.app.ui.common.FunTheme
import com.tqascend.sunnysillyworld.app.util.Lang

/** Context bọc Activity nhưng dùng Resources theo ngôn ngữ đã chọn. */
class LocaleContext(base: Context, private val res: Resources) : android.content.ContextWrapper(base) {
    override fun getResources(): Resources = res
}

/** Activity gốc (giống ST002, bỏ phần quảng cáo): ngôn ngữ, ẩn thanh điều hướng, edge-to-edge. */
abstract class BaseActivity : ComponentActivity() {

    /** ID native collapsible hiện ở đáy màn; null = màn này không có native (giống ST002). */
    @StringRes
    protected open val nativeCollapId: Int? = null

    /** Native thường nằm DƯỚI nội dung (Language/Intro/Permission), có shimmer lúc tải. */
    protected open val nativeInline: NativeInline? = null

    /**
     * Khoá chế độ khách cho màn game: đặt 1 khoá riêng mỗi trò (vd. "shoot"). Chưa đăng nhập thì
     * thời gian chơi trò đó được cộng dồn; quá [Config.GUEST_PLAY_MIN] phút sẽ hiện hộp thoại bắt đăng nhập / đăng ký.
     * null = màn này không giới hạn.
     */
    protected open val guestGameKey: String? = null

    /** Màn game cần mạng: mất mạng lúc đang chơi → tạm dừng game + hộp thoại bắt bật mạng mới chơi tiếp. */
    protected open val requireNetwork: Boolean = false

    /** Ẩn/hiện native inline (Intro ẩn ở trang đầu). */
    protected val nativeInlineVisible = mutableStateOf(true)

    /** Game toàn màn hình thì ẩn luôn thanh trạng thái. */
    protected open val immersive: Boolean = false

    /**
     * Tablet (smallestWidth >= 600dp) được xoay tự do thay vì khoá dọc như điện thoại.
     * Android 16+ cũng bỏ qua khoá xoay trên màn lớn, nên mọi màn đều phải hiển thị được cả ngang lẫn dọc.
     * Màn nào chỉ hợp 1 chiều (vd. game bắn bóng nằm ngang) thì override = false để giữ khoá trong Manifest.
     */
    protected open val freeRotationOnTablet: Boolean = true

    @Composable
    protected abstract fun ScreenContent()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.tqascend.sunnysillyworld.app.util.Lang.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (freeRotationOnTablet && isTablet()) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        hideBars()
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        com.tqascend.sunnysillyworld.app.util.Lang.code = com.tqascend.sunnysillyworld.app.util.Lang.current(this)
        setContent {
            val lang = com.tqascend.sunnysillyworld.app.util.Lang.code
            val lctx = remember(lang) { LocaleContext(this, com.tqascend.sunnysillyworld.app.util.Lang.wrap(this).resources) }
            val cfg = lctx.resources.configuration
            val dir = if (TextUtils.getLayoutDirectionFromLocale(cfg.locales[0]) == View.LAYOUT_DIRECTION_RTL)
                LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(
                LocalContext provides lctx,
                LocalConfiguration provides cfg,
                LocalLayoutDirection provides dir
            ) {
                val online = rememberOnline()
                CompositionLocalProvider(
                    com.tqascend.sunnysillyworld.app.util.Net.LocalWhenOnline provides { action -> whenOnline(action) },
                    com.tqascend.sunnysillyworld.app.util.Net.LocalOnline provides online
                ) {
                com.tqascend.sunnysillyworld.app.ui.common.FunTheme {
                    val adId = nativeCollapId
                    val inline = nativeInline
                    val netLost = requireNetwork && !online
                    CompositionLocalProvider(com.tqascend.sunnysillyworld.app.ui.common.LocalGamePaused provides netLost) {
                    BoxWithConstraints(Modifier.fillMaxSize()) {
                        // Ô quảng cáo CAO CỐ ĐỊNH ngay từ đầu: lúc ad đang tải, tải xong, bị thu gọn (thư viện xoá view)
                        // hay tự tải lại sau đếm ngược thì nội dung phía trên cũng không bị co/giãn, đẩy lên đẩy xuống.
                        val adH = minOf(AD_SLOT_MAX, maxHeight * 0.4f)
                        when {
                            inline != null -> Column(Modifier.fillMaxSize()) {
                                Box(Modifier.weight(1f)) { ScreenContent() }
                                NativeInlineAd(inline, adH, nativeInlineVisible.value)
                            }

                            adId == null -> ScreenContent()
                            // native collapsible NỔI đè lên đáy màn (không chừa chỗ, không đẩy nội dung lên);
                            // thu gọn (nút ⌄) thì thư viện xoá view → nội dung bên dưới hiện lại đầy đủ
                            else -> Box(Modifier.fillMaxSize()) {
                                ScreenContent()
                                Box(Modifier.align(Alignment.BottomCenter)) {
                                    NativeCollapAd(
                                        adId,
                                        adH
                                    )
                                }
                            }
                        }
                        guestGameKey?.let { GuestGate(it) }
                        if (netLost) NoNetworkDialog(onClose = { finish() })
                        // bấm nút cần mạng (Firebase / quảng cáo) lúc offline → hộp thoại; có mạng lại thì tự tắt
                        else if (netAsk.value) {
                            if (online) netAsk.value = false
                            else NoNetworkDialog(onClose = { netAsk.value = false }, closeText = R.string.cancel)
                        }
                    }
                    }
                }
                }
            }
        }
        window.decorView.post { initAdsOnce() }
    }

    /** Đã đăng nhập Firebase chưa; null = chưa cấu hình Firebase (không khoá). */
    private fun loggedIn(): Boolean? = runCatching {
        if (com.google.firebase.FirebaseApp.getApps(this).isEmpty()) null
        else com.google.firebase.auth.FirebaseAuth.getInstance().currentUser != null
    }.getOrNull()

    /** Đang hiện hộp thoại "cần mạng" do [whenOnline] bật. */
    private val netAsk = mutableStateOf(false)

    /** true nếu có mạng; mất mạng thì hiện hộp thoại "Mất kết nối mạng" và trả false. */
    fun requireOnline(): Boolean { if (isOnline()) return true; netAsk.value = true; return false }

    /** Có mạng thì chạy [action]; mất mạng thì hiện hộp thoại "Mất kết nối mạng" và không chạy. */
    fun whenOnline(action: () -> Unit) {
        if (isOnline()) action() else netAsk.value = true
    }

    /** Trạng thái có mạng, cập nhật trực tiếp theo ConnectivityManager. */
    @Composable
    protected fun rememberOnline(): Boolean {
        val online = remember { mutableStateOf(isOnline()) }
        DisposableEffect(Unit) {
            val cm = getSystemService(ConnectivityManager::class.java)
            val cb = object : ConnectivityManager.NetworkCallback() {
                private fun refresh() { val v = isOnline(); window.decorView.post { online.value = v } }
                override fun onAvailable(network: android.net.Network) = refresh()
                override fun onLost(network: android.net.Network) = refresh()
                override fun onCapabilitiesChanged(network: android.net.Network, caps: NetworkCapabilities) = refresh()
            }
            runCatching { cm?.registerDefaultNetworkCallback(cb) }
            onDispose { runCatching { cm?.unregisterNetworkCallback(cb) } }
        }
        return online.value
    }

    /**
     * Hộp thoại "Mất kết nối mạng". Tự tắt khi có mạng lại (nếu dùng cùng [rememberOnline]).
     * [onClose]: nút Về trang chủ / Back.
     */
    @Composable
    protected fun NoNetworkDialog(@StringRes closeText: Int = R.string.guest_home, onClose: () -> Unit) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onClose,
            properties = androidx.compose.ui.window.DialogProperties(dismissOnClickOutside = false),
            icon = { androidx.compose.material3.Text("📶", fontSize = 34.sp) },
            title = { androidx.compose.material3.Text(stringResource(R.string.net_title), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center) },
            text = { androidx.compose.material3.Text(stringResource(R.string.net_msg), textAlign = TextAlign.Center) },
            confirmButton = {
                androidx.compose.material3.Button(onClick = {
                    runCatching { startActivity(android.content.Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)) }
                }) { androidx.compose.material3.Text(stringResource(R.string.net_settings)) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = onClose) { androidx.compose.material3.Text(stringResource(closeText)) }
            }
        )
    }

    private val guestPrefs get() = getSharedPreferences("guest_play", MODE_PRIVATE)
    private val guestLimitSec get() = com.tqascend.sunnysillyworld.app.model.Config.GUEST_PLAY_MIN * 30

    /** Khách (chưa đăng nhập) đã chơi thử trò [key] rồi → không được vào lại nữa, phải đăng nhập / đăng ký. */
    protected fun guestLocked(key: String): Boolean = loggedIn() == false &&
        (guestPrefs.getBoolean("${key}_tried", false) || guestPrefs.getInt(key, 0) >= guestLimitSec)

    /**
     * Chế độ khách cho màn game [key]: mỗi trò chỉ được chơi thử 1 lần, tối đa [Config.GUEST_PLAY_MIN] phút.
     * Hết giờ, hoặc vào lại trò đã chơi thử → hiện hộp thoại bắt đăng nhập / đăng ký.
     * Đăng nhập xong quay lại màn thì hộp thoại tự tắt.
     */
    @Composable
    private fun GuestGate(key: String) {
        val prefs = remember { guestPrefs }
        // đã chơi thử trò này ở lần trước chưa (giữ qua xoay màn để lần này không tự khoá)
        val triedBefore = androidx.compose.runtime.saveable.rememberSaveable { prefs.getBoolean("${key}_tried", false) }
        var locked by remember { mutableStateOf(false) }
        var replay by remember { mutableStateOf(false) }
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(key) {
            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                while (true) {
                    val guest = loggedIn() == false
                    if (!guest) { locked = false; break }
                    if (!prefs.getBoolean("${key}_tried", false)) prefs.edit().putBoolean("${key}_tried", true).apply()
                    val used = prefs.getInt(key, 0)
                    replay = triedBefore
                    locked = triedBefore || used >= guestLimitSec
                    kotlinx.coroutines.delay(1000)
                    if (!locked) prefs.edit().putInt(key, used + 1).apply()
                }
            }
        }
        if (locked) GuestLoginDialog(replay) { finish() }
    }

    /** Hộp thoại "Đăng nhập để chơi tiếp" ([replay] = vào lại trò đã chơi thử). [onClose]: Về trang chủ / Back. */
    @Composable
    protected fun GuestLoginDialog(replay: Boolean, onClose: () -> Unit) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onClose,
            properties = androidx.compose.ui.window.DialogProperties(dismissOnClickOutside = false),
            icon = { androidx.compose.material3.Text("🔒", fontSize = 34.sp) },
            title = { androidx.compose.material3.Text(stringResource(R.string.guest_title), fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center) },
            text = {
                androidx.compose.material3.Text(
                    if (replay) stringResource(R.string.guest_msg_replay)
                    else stringResource(R.string.guest_msg, com.tqascend.sunnysillyworld.app.model.Config.GUEST_PLAY_MIN),
                    textAlign = TextAlign.Center
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(onClick = { open(com.tqascend.sunnysillyworld.app.ui.account.LoginActivity::class.java) }) {
                    androidx.compose.material3.Text(stringResource(R.string.acc_login_btn))
                }
            },
            dismissButton = {
                androidx.compose.foundation.layout.Row {
                    androidx.compose.material3.TextButton(onClick = onClose) { androidx.compose.material3.Text(stringResource(R.string.guest_home)) }
                    androidx.compose.material3.TextButton(onClick = { open(com.tqascend.sunnysillyworld.app.ui.account.RegisterActivity::class.java) }) {
                        androidx.compose.material3.Text(stringResource(R.string.acc_register_btn))
                    }
                }
            }
        )
    }

    /** Có mạng lúc mở màn thì mới giữ chỗ + tải quảng cáo (chốt 1 lần để ô quảng cáo không hiện/ẩn giữa chừng). */
    private val adsOnline by lazy { isOnline() }

    /**
     * Ô chứa quảng cáo: chiều cao cố định [height], quảng cáo nằm trong và bị cắt nếu cao hơn.
     * [visible] = false thì ẩn quảng cáo và thu ô về 0 (view vẫn giữ để tải ngầm).
     */
    @Composable
    private fun AdSlot(height: Dp, visible: Boolean = true, factory: () -> FrameLayout) {
        val noAds by com.tqascend.sunnysillyworld.app.util.NoAds.active.collectAsState()
        if (!adsOnline || noAds) return
        // ẩn (vd. trang 1 của Intro) thì thu ô về 0 để nội dung chiếm hết màn, không để lại khoảng trống đẩy nội dung lên;
        // view quảng cáo vẫn được giữ (cao 0) để tiếp tục tải ngầm, hiện lại thì mở ra mượt.
        val h by androidx.compose.animation.core.animateDpAsState(if (visible) height else 0.dp, label = "adSlot")
        Box(Modifier.fillMaxWidth().then(if (visible) Modifier.navigationBarsPadding() else Modifier).height(h).clipToBounds()) {
            AndroidView(
                modifier = Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true),
                factory = { _ -> factory() },
                update = { it.visibility = if (visible) View.VISIBLE else View.INVISIBLE }
            )
        }
    }

    @Composable
    private fun NativeInlineAd(ad: NativeInline, height: Dp, visible: Boolean) = AdSlot(height, visible) {
        inlineFrame?.also { (it.parent as? ViewGroup)?.removeView(it) } ?: FrameLayout(this).also { frame ->
            inlineFrame = frame
            LayoutInflater.from(this).inflate(ad.shimmerLayout, frame, true)
            frame.post { Admob.getInstance().loadNativeAd(this, getString(ad.adId), frame, ad.layout) }
        }
    }
    private var inlineFrame: FrameLayout? = null

    /** Native collapsible nổi ở đáy, cao theo nội dung (tối đa [maxHeight]); khi trống thì không chiếm chỗ / không chặn chạm. */
    @Composable
    private fun NativeCollapAd(@StringRes adId: Int, maxHeight: Dp) {
        val noAds by com.tqascend.sunnysillyworld.app.util.NoAds.active.collectAsState()
        if (!adsOnline || noAds) return
        AndroidView(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().heightIn(max = maxHeight).clipToBounds(),
            factory = { FrameLayout(this).also { frame -> Admob.getInstance().loadNativeCollapNotBanner(this, getString(adId), frame) } }
        )
    }

    /** Việc chờ chạy sau khi video Super NoAds (thay quảng cáo) đóng. */
    private var afterFallback: (() -> Unit)? = null
    private val fallbackLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        afterFallback.also { afterFallback = null }?.invoke()
    }

    /**
     * Phát ngay video Super NoAds (res/raw/super_noads.mp4) thay quảng cáo; xem hết video thì chạy [action] (chuyển màn).
     * Chỉ khi chưa chép file video vào project mới chạy [action] luôn.
     */
    protected fun playFallbackVideo(action: () -> Unit) = playFallbackVideo(false, action)

    /** [skippable] = true: có nút "Bỏ qua" sau vài giây (video sau Splash). */
    protected fun playFallbackVideo(skippable: Boolean, action: () -> Unit) {
        if (com.tqascend.sunnysillyworld.app.ui.ads.FallbackVideoActivity.Companion.videoRes(this) == 0) {
            android.util.Log.w("Ads", "Thiếu res/raw/super_noads.mp4 → bỏ qua video thay quảng cáo")
            action(); return
        }
        afterFallback = action
        fallbackLauncher.launch(Intent(this, com.tqascend.sunnysillyworld.app.ui.ads.FallbackVideoActivity::class.java)
            .putExtra(com.tqascend.sunnysillyworld.app.ui.ads.FallbackVideoActivity.EXTRA_SKIPPABLE, skippable))
    }

    /** Đang bật quảng cáo nhưng chưa tải được inter nào. */
    private fun interMissing(): Boolean = Admob.isShowAllAds && AdsUtils.interstitialAd == null

    /**
     * Hiện inter rồi chạy [action] (luôn chạy đúng 1 lần, kể cả khi lỗi / không có mạng).
     * Không có mạng hoặc chưa tải được inter → phát video Super NoAds thay thế.
     */
    fun showInter(action: () -> Unit) {
        if (com.tqascend.sunnysillyworld.app.util.NoAds.isActive) { action(); return }   // Super NoAds: không quảng cáo
        if (!isOnline() || interMissing()) {
            if (isOnline()) Admob.getInstance().loadInterAll(this, getString(R.string.inter_all))   // thử tải lại cho lần sau
            playFallbackVideo(action); return
        }
        val done = AtomicBoolean(false)
        fun next() { if (done.compareAndSet(false, true)) runOnUiThread(action) }
        Admob.getInstance().showInterAll(this, object : InterCallback() {
            override fun onNextAction() = next()
            override fun onAdClosed() = next()
            override fun onAdClosedByUser() = next()
            // inter lỗi → phát video thay thế, xem xong mới chuyển màn
            override fun onAdFailedToLoad(error: LoadAdError?) { if (done.compareAndSet(false, true)) runOnUiThread { playFallbackVideo(action) } }
            override fun onAdFailedToShow(adError: AdError?) { if (done.compareAndSet(false, true)) runOnUiThread { playFallbackVideo(action) } }
        }, increaseInterCount())
    }

    /**
     * Hỏi xem quảng cáo có thưởng; xem xong (nhận thưởng) thì chạy [onReward].
     * Không có mạng / chưa tải được reward / lỗi hiển thị → phát video Super NoAds rồi vẫn cho vào.
     * Đóng quảng cáo giữa chừng (chưa nhận thưởng) thì không vào.
     */
    fun showReward(onReward: () -> Unit) {
        if (com.tqascend.sunnysillyworld.app.util.NoAds.isActive) { onReward(); return }   // Super NoAds: vào thẳng
        // chưa có reward (mất mạng / chưa tải được) → phát video thay thế luôn, xem xong vào game
        if (!isOnline() || !Admob.isShowAllAds || Admob.getInstance().getRewardedAd() == null) {
            if (isOnline()) Admob.getInstance().initRewardAds(this, getString(R.string.reward_all))
            playFallbackVideo(onReward); return
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.reward_title)
            .setMessage(R.string.reward_msg)
            .setPositiveButton(R.string.reward_watch) { _, _ -> runReward(onReward) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun runReward(onReward: () -> Unit) {
        val ad = Admob.getInstance().getRewardedAd()
        if (!isOnline() || !Admob.isShowAllAds || ad == null) {
            if (isOnline()) Admob.getInstance().initRewardAds(this, getString(R.string.reward_all))
            playFallbackVideo(onReward); return
        }
        var earned = false
        val done = AtomicBoolean(false)
        fun reload() = Admob.getInstance().initRewardAds(this, getString(R.string.reward_all))
        Admob.getInstance().showRewardAds(this, object : RewardCallback() {
            override fun onEarnedReward(item: RewardItem) { earned = true }
            override fun onAdClosed() {
                reload()
                if (earned && done.compareAndSet(false, true)) runOnUiThread(onReward)
            }
            override fun onAdFailedToShow(code: Int) {
                reload()
                if (done.compareAndSet(false, true)) runOnUiThread { playFallbackVideo(onReward) }
            }
        }, ad)
    }

    private fun increaseInterCount(): Int {
        val prefs = getSharedPreferences("ads_count", MODE_PRIVATE)
        val count = prefs.getInt(KEY_INTER_COUNT, 0) + 1
        prefs.edit().putInt(KEY_INTER_COUNT, count).apply()
        return count
    }

    private fun initAdsOnce() {
        if (com.tqascend.sunnysillyworld.app.util.NoAds.isActive) return
        if (!adsInitialized.compareAndSet(false, true)) return
        Admob.getInstance().setTimeLimitShowAds(INTER_GAP_MS)
        Admob.getInstance().loadNativeAll(this, getString(R.string.native_all))
        Admob.getInstance().loadInterAll(this, getString(R.string.inter_all))
        Admob.getInstance().initRewardAds(this, getString(R.string.reward_all))
    }

    fun isTablet(): Boolean = resources.configuration.smallestScreenWidthDp >= 600

    fun isOnline(): Boolean = com.tqascend.sunnysillyworld.app.util.Net.isOnline(this)

    companion object {
        private const val KEY_INTER_COUNT = "GLOBAL_INTER_COUNT"
        /** Giãn cách giữa 2 lần hiện inter. */
        private const val INTER_GAP_MS = 20_000L
        private val adsInitialized = AtomicBoolean(false)
        /** Chiều cao tối đa của ô quảng cáo (bằng giới hạn cũ); màn thấp thì lấy tối đa 40% chiều cao. */
        private val AD_SLOT_MAX = 260.dp
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    private fun hideBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(if (immersive) WindowInsetsCompat.Type.systemBars() else WindowInsetsCompat.Type.navigationBars())
        }
    }
}

/** Cấu hình native inline: ID quảng cáo, layout native và layout shimmer (lấy từ thư viện Adsmod). */
class NativeInline(
    @StringRes val adId: Int,
    @LayoutRes val layout: Int = com.leking.ads.R.layout.ads_native_collap_avg,
    @LayoutRes val shimmerLayout: Int = com.leking.ads.R.layout.ads_native_collap_avg_shimmer
)

/** Mở Activity khác; [finishSelf] để đóng màn hiện tại, [clearTask] để xoá hết các màn trước. */
fun Activity.open(cls: Class<out Activity>, finishSelf: Boolean = false, clearTask: Boolean = false, extras: Intent.() -> Unit = {}) {
    val i = Intent(this, cls).apply(extras)
    if (clearTask) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    startActivity(i)
    if (finishSelf && !clearTask) finish()
}
