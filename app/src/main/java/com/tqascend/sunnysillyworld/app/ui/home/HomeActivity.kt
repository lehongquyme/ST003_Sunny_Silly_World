package com.tqascend.sunnysillyworld.app.ui.home

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Menu
import androidx.activity.compose.BackHandler
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.ui.account.LoginActivity
import com.tqascend.sunnysillyworld.app.ui.base.open
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class HomeActivity : com.tqascend.sunnysillyworld.app.ui.base.BaseActivity() {
    override val nativeCollapId: Int = R.string.native_cl_home

    @Composable
    override fun ScreenContent() {
        // inter trước khi vào game (giống ST002); màn Ngôn ngữ thì vào thẳng
        // khách đã chơi thử trò này rồi → bắt đăng nhập / đăng ký (không mở trò, không hiện quảng cáo)
        var guestBlocked by remember { mutableStateOf(false) }
        if (guestBlocked) GuestLoginDialog(replay = true) { guestBlocked = false }
        // bấm trò cần mạng khi đang offline → hộp thoại mất mạng (có mạng lại thì tự tắt)
        var needNet by remember { mutableStateOf(false) }
        val online = rememberOnline()
        if (needNet && !online) NoNetworkDialog { needNet = false } else if (needNet) needNet = false
        HomeScreen { target ->
            // Log khi bấm item ở Home: home_click_prank / shoot / cake / jump / language
            val route = when (target) {
                com.tqascend.sunnysillyworld.app.ui.prank.PrankActivity::class.java -> "prank"; com.tqascend.sunnysillyworld.app.ui.shoot.ShootActivity::class.java -> "shoot"
                com.tqascend.sunnysillyworld.app.ui.cake.CakeActivity::class.java -> "cake"; com.tqascend.sunnysillyworld.app.ui.jump.JumpSelectActivity::class.java -> "jump"
                com.tqascend.sunnysillyworld.app.ui.language.LanguageActivity::class.java -> "language"
                LoginActivity::class.java, com.tqascend.sunnysillyworld.app.ui.account.ProfileActivity::class.java -> "avatar"
                com.tqascend.sunnysillyworld.app.ui.noads.NoAdsActivity::class.java -> "noads"
                com.tqascend.sunnysillyworld.app.ui.leaderboard.LeaderboardActivity::class.java -> "top50"
                else -> target.simpleName
            }
            com.tqascend.sunnysillyworld.app.util.Analytics.log("home_click_$route", route)
            // item đầu (Chọc ghẹo) không cần mạng; Bắn bóng / Xếp bánh / Nhảy (quảng cáo + điểm Firebase),
            // Premium và Bảng xếp hạng (Firebase) phải có mạng
            if (route in listOf("shoot", "cake", "jump", "noads", "top50") && !isOnline()) {
                needNet = true; return@HomeScreen
            }
            if (route in listOf("prank", "shoot", "cake", "jump") && guestLocked(route)) {
                guestBlocked = true; return@HomeScreen
            }
            // Wake Prank / ngôn ngữ / tài khoản vào thẳng (không quảng cáo); Bắn bóng cần xem reward; còn lại hiện inter
            when (route) {
                "prank", "language", "avatar", "noads", "top50" -> open(target)
                "shoot" -> showReward { open(target) }   // Bắn bóng: xem quảng cáo có thưởng để vào
                else -> showInter { open(target) }
            }
        }
    }
}

@HiltViewModel
class HomeViewModel @Inject constructor(repo: com.tqascend.sunnysillyworld.app.data.ScoreRepo, private val api: com.tqascend.sunnysillyworld.app.data.LeaderboardApi, private val users: com.tqascend.sunnysillyworld.app.data.UserRepo) : ViewModel() {
    /** Điểm lấy thẳng từ Firebase khi đã đăng nhập (cùng số với Bảng xếp hạng), xem UserRepo.points. */
    val points: StateFlow<com.tqascend.sunnysillyworld.app.data.UserRepo.Points> = users.points
    /** Người dùng đang đăng nhập (null = khách). */
    val user: StateFlow<com.tqascend.sunnysillyworld.app.data.UserProfile?> = users.profile
    val isLoggedIn: Boolean get() = users.isLoggedIn
    private val _top3 = MutableStateFlow<com.tqascend.sunnysillyworld.app.data.Top3State>(
        com.tqascend.sunnysillyworld.app.data.Top3State.Loading)
    val top3 = _top3.asStateFlow()

    init {
        // điểm vừa được đẩy lên server (sau khi chơi xong) → tải lại bảng xếp hạng cho đúng số mới
        viewModelScope.launch { users.syncedAt.collect { if (it > 0) loadTop3() } }
    }

    val checkInDay = users.checkInDay
    val checkInStreak = users.checkInStreak

    /** Điểm danh; trả về thông báo (string res) để hiện Toast. */
    fun checkIn(onDone: (com.tqascend.sunnysillyworld.app.data.UserRepo.CheckInResult) -> Unit) {
        viewModelScope.launch { onDone(users.checkIn()) }
    }

    fun loadTop3() {
        if (_top3.value !is com.tqascend.sunnysillyworld.app.data.Top3State.Loaded) _top3.value = com.tqascend.sunnysillyworld.app.data.Top3State.Loading
        viewModelScope.launch { _top3.value = api.top3() }
    }
}

@Composable
fun HomeScreen(vm: HomeViewModel = hiltViewModel(), onOpen: (Class<out Activity>) -> Unit) {
    val points by vm.points.collectAsStateWithLifecycle()
    val score = points.score
    val top3 by vm.top3.collectAsStateWithLifecycle()
    val user by vm.user.collectAsStateWithLifecycle()
    // tải lại bảng xếp hạng mỗi lần quay về Home, và ngay khi có mạng trở lại
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.loadTop3() }
    val online = com.tqascend.sunnysillyworld.app.util.Net.LocalOnline.current
    LaunchedEffect(online) { if (online && top3 is com.tqascend.sunnysillyworld.app.data.Top3State.Error) vm.loadTop3() }
    val whenOnline = com.tqascend.sunnysillyworld.app.util.Net.LocalWhenOnline.current
    val ctx = LocalContext.current
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var rated by remember { mutableStateOf(com.tqascend.sunnysillyworld.app.util.AppActions.isRated(ctx)) }
    var rateOpen by remember { mutableStateOf(false) }
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "1.0" }
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    fun closeThen(action: () -> Unit) { scope.launch { drawer.close() }; action() }

    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color(0xFFFFF6E5),
                drawerShape = RoundedCornerShape(topEnd = 0.dp, bottomEnd = 32.dp),
                windowInsets = WindowInsets(0, 0, 0, 0),
                modifier = Modifier.widthIn(max = 320.dp)
            ) {
                HomeDrawerContent(
                    rated = rated, version = version,
                    onLanguage = { closeThen { onOpen(com.tqascend.sunnysillyworld.app.ui.language.LanguageActivity::class.java) } },
                    onRate = { com.tqascend.sunnysillyworld.app.util.Analytics.log("home_click_rate"); closeThen { rateOpen = true } },
                    onShare = { com.tqascend.sunnysillyworld.app.util.Analytics.log("home_click_share"); closeThen { com.tqascend.sunnysillyworld.app.util.AppActions.share(ctx) } },
                    onPolicy = { com.tqascend.sunnysillyworld.app.util.Analytics.log("home_click_policy"); closeThen { com.tqascend.sunnysillyworld.app.util.AppActions.openPolicy(ctx) } }
                )
            }
        }
    ) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFD1C4E9), Color(0xFFFFF6E5))))
            .safeDrawingPadding().padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(Modifier.widthIn(max = 920.dp).fillMaxWidth().weight(1f)) {
        // tablet / màn rộng: 4 thẻ game trên 1 hàng; điện thoại: 2 cột
        val cols = if (maxWidth >= 600.dp) 4 else 2
        Column(Modifier.fillMaxSize()) {
            com.tqascend.sunnysillyworld.app.ui.common.AppBarShell(
                Modifier.padding(horizontal = 8.dp),
                left = {
                    com.tqascend.sunnysillyworld.app.ui.common.AppBarButton(
                        Icons.Default.Menu,
                        "Menu"
                    ) { com.tqascend.sunnysillyworld.app.util.Analytics.log("home_click_menu"); scope.launch { drawer.open() } }
                },
                center = {
                    com.tqascend.sunnysillyworld.app.ui.common.AppBarTitle(
                        "🎮 Sunny Silly World",
                        Color(0xFF4527A0)
                    )
                },
                right = {
                    // avatar người dùng: đã đăng nhập thì mở màn sửa thông tin, chưa thì mở Đăng nhập
                    Box(
                        Modifier.size(44.dp).shadow(3.dp, CircleShape)
                            .background(Color.White, CircleShape).clip(CircleShape)
                            .clickable { onOpen(if (vm.isLoggedIn) com.tqascend.sunnysillyworld.app.ui.account.ProfileActivity::class.java else LoginActivity::class.java) },
                        contentAlignment = Alignment.Center
                    ) {
                        com.tqascend.sunnysillyworld.app.ui.common.UserAvatar(
                            user,
                            38.dp
                        )
                    }
                }
            )
            // Premium (không quảng cáo): nút nằm ngay dưới nút menu ☰
            Row(
                Modifier.padding(start = 8.dp, top = 2.dp, bottom = 6.dp).shadow(4.dp, CircleShape)
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFFD54F), Color(0xFFFF8F00))), CircleShape)
                    .clip(CircleShape)
                    .clickable { com.tqascend.sunnysillyworld.app.util.Analytics.log("home_click_noads"); onOpen(com.tqascend.sunnysillyworld.app.ui.noads.NoAdsActivity::class.java) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("👑", fontSize = 16.sp)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.menu_noads), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
            }
            LazyVerticalGrid(
                GridCells.Fixed(cols),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.home_subtitle), fontSize = 16.sp, color = Color(0xFF5E35B1), textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        com.tqascend.sunnysillyworld.app.ui.common.Pill(
                            if (points.ready) stringResource(R.string.home_points, score.total)
                            else stringResource(R.string.points_loading)
                        )
                        Spacer(Modifier.height(10.dp))
                        CheckInButton(vm)
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Top3Card(top3,
                    onRetry = { com.tqascend.sunnysillyworld.app.util.Analytics.log("home_click_top3_refresh"); whenOnline { vm.loadTop3() } },
                    onSeeAll = { onOpen(com.tqascend.sunnysillyworld.app.ui.leaderboard.LeaderboardActivity::class.java) }) }
                item { HomeCard("😴", stringResource(R.string.t_prank), stringResource(R.string.hint_prank), Color(0xFF7E57C2)) { onOpen(
                    com.tqascend.sunnysillyworld.app.ui.prank.PrankActivity::class.java) } }
                item { HomeCard("🔫", stringResource(R.string.t_shoot), stringResource(R.string.hint_best, score.bestShoot), Color(0xFFEF5350)) { onOpen(
                    com.tqascend.sunnysillyworld.app.ui.shoot.ShootActivity::class.java) } }
                item { HomeCard("🎂", stringResource(R.string.t_cake), stringResource(R.string.hint_best, score.bestCake), Color(0xFFEC407A)) { onOpen(
                    com.tqascend.sunnysillyworld.app.ui.cake.CakeActivity::class.java) } }
                item { HomeCard("🐸", stringResource(R.string.t_jump), stringResource(R.string.hint_best, score.bestJump), Color(0xFF43A047)) { onOpen(
                    com.tqascend.sunnysillyworld.app.ui.jump.JumpSelectActivity::class.java) } }
            }
        }
        }
    }
    }
    if (rateOpen) RateDialog(onDismiss = { rateOpen = false }, onRated = { rateOpen = false; rated = true })
}


@Composable
private fun Top3Card(state: com.tqascend.sunnysillyworld.app.data.Top3State, onRetry: () -> Unit, onSeeAll: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().shadow(6.dp, shape).background(Color.White, shape).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                stringResource(R.string.top3_title),
                Modifier.weight(1f),
                fontSize = 18.sp,
                minFontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF4E342E)
            )
            Icon(Icons.Default.Refresh, "Refresh", tint = Color(0xFF9E9E9E), modifier = Modifier.clip(CircleShape).clickable(onClick = onRetry).padding(8.dp).size(22.dp))
        }
        Spacer(Modifier.height(10.dp))
        when (state) {
            com.tqascend.sunnysillyworld.app.data.Top3State.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.top3_loading), color = Color(0xFF757575), modifier = Modifier.weight(1f))
            }
            com.tqascend.sunnysillyworld.app.data.Top3State.Error -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.top3_error), color = Color(0xFFD32F2F), modifier = Modifier.weight(1f))
                TextButton(onClick = onRetry) { Text(stringResource(R.string.top3_retry)) }
            }
            is com.tqascend.sunnysillyworld.app.data.Top3State.Loaded -> {
                val medals = listOf("🥇" to Color(0xFFFFECB3), "🥈" to Color(0xFFF5F5F5), "🥉" to Color(0xFFFBE9E7))
                // Bục vinh quang: hạng 2 – hạng 1 (giữa, cao nhất) – hạng 3
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    listOf(1, 0, 2).forEach { i ->
                        val e = state.list.getOrNull(i)
                        if (e == null) { Spacer(Modifier.weight(1f)); return@forEach }
                        Column(
                            Modifier.weight(if (i == 0) 1.15f else 1f)
                                .background(medals[i].second, RoundedCornerShape(16.dp))
                                .padding(top = if (i == 0) 16.dp else 8.dp, bottom = if (i == 0) 14.dp else 8.dp, start = 6.dp, end = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(medals[i].first, fontSize = if (i == 0) 36.sp else 26.sp)
                            Text(e.name, fontSize = if (i == 0) 15.sp else 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${e.score}", maxLines = 1, fontSize = if (i == 0) 19.sp else 15.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFE65100))
                        }
                    }
                }
                if (state.demo) Text(stringResource(R.string.top3_demo), fontSize = 11.sp, color = Color(0xFF9E9E9E), modifier = Modifier.padding(top = 6.dp))
            }
        }
        // dòng mở bảng xếp hạng Top 50
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF3E5F5)).clickable(onClick = onSeeAll)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🏆", fontSize = 18.sp)
            Spacer(Modifier.width(8.dp))
            com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                stringResource(R.string.top50_link), Modifier.weight(1f),
                fontSize = 15.sp, minFontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6A1B9A)
            )
            Text("›", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6A1B9A))
        }
    }
}

/** Nút điểm danh hằng ngày (+10 điểm); đã điểm danh hôm nay thì hiện trạng thái. */
@Composable
private fun CheckInButton(vm: HomeViewModel) {
    val ctx = LocalContext.current
    val whenOnline = com.tqascend.sunnysillyworld.app.util.Net.LocalWhenOnline.current
    val day by vm.checkInDay.collectAsStateWithLifecycle()
    val streak by vm.checkInStreak.collectAsStateWithLifecycle()
    // cập nhật "hôm nay" mỗi phút (qua nửa đêm theo giờ server thì nút sáng lại)
    var today by remember { mutableLongStateOf(com.tqascend.sunnysillyworld.app.util.TrustedTime.dayIndex()) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); today = com.tqascend.sunnysillyworld.app.util.TrustedTime.dayIndex() } }
    var busy by remember { mutableStateOf(false) }
    val done = day >= today
    val cfg = com.tqascend.sunnysillyworld.app.model.Config
    // ngày trong chuỗi đang hiển thị: hôm nay đã điểm danh → streak; hôm qua có → lần tới là streak+1; bỏ lỡ → về 0
    val shown = when { done -> streak; day == today - 1 -> streak % cfg.CHECKIN_STREAK_DAYS; else -> 0 }
    val nextDay = shown + 1
    val pts = cfg.CHECKIN_POINTS + if (nextDay == cfg.CHECKIN_STREAK_DAYS) cfg.CHECKIN_STREAK_BONUS else 0
    Row(
        Modifier.shadow(if (done) 0.dp else 5.dp, CircleShape)
            .background(if (done) Brush.horizontalGradient(listOf(Color(0xFFE8F5E9), Color(0xFFE8F5E9)))
                else Brush.horizontalGradient(listOf(Color(0xFF66BB6A), Color(0xFF26A69A))), CircleShape)
            .clip(CircleShape)
            .clickable(enabled = !done && !busy) { whenOnline {
                busy = true
                com.tqascend.sunnysillyworld.app.util.Analytics.log("home_click_checkin")
                vm.checkIn { r ->
                    busy = false
                    val msg = when (r) {
                        is com.tqascend.sunnysillyworld.app.data.UserRepo.CheckInResult.Ok ->
                            if (r.streak == cfg.CHECKIN_STREAK_DAYS) ctx.getString(R.string.checkin_ok_bonus, r.points)
                            else ctx.getString(R.string.checkin_ok, r.points)
                        com.tqascend.sunnysillyworld.app.data.UserRepo.CheckInResult.Already -> ctx.getString(R.string.checkin_done)
                        com.tqascend.sunnysillyworld.app.data.UserRepo.CheckInResult.NeedNetwork -> ctx.getString(R.string.checkin_net)
                        com.tqascend.sunnysillyworld.app.data.UserRepo.CheckInResult.Failed -> ctx.getString(R.string.checkin_time)
                    }
                    android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show()
                }
            } }
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
        else Text(if (done) "✅" else "📅", fontSize = 16.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            if (done) stringResource(R.string.checkin_done) else stringResource(R.string.checkin_btn_day, nextDay, pts),
            fontSize = 14.sp, fontWeight = FontWeight.ExtraBold,
            color = if (done) Color(0xFF2E7D32) else Color.White, maxLines = 1
        )
    }
    Spacer(Modifier.height(8.dp))
    StreakRow(filled = shown)
}

/** 7 ô chuỗi điểm danh: ô đã điểm danh tô xanh ✓, ô ngày 7 là hộp quà (+20 điểm thưởng). */
@Composable
private fun StreakRow(filled: Int) {
    val cfg = com.tqascend.sunnysillyworld.app.model.Config
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (d in 1..cfg.CHECKIN_STREAK_DAYS) {
                val got = d <= filled
                val gift = d == cfg.CHECKIN_STREAK_DAYS
                Box(
                    Modifier.size(if (gift) 36.dp else 30.dp)
                        .background(
                            when { got -> Color(0xFF43A047); gift -> Color(0xFFFFE082); else -> Color.White },
                            CircleShape
                        )
                        .border(1.5.dp, if (got) Color(0xFF2E7D32) else if (gift) Color(0xFFFFA000) else Color(0xFFD1C4E9), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when { got -> "✓"; gift -> "🎁"; else -> "$d" },
                        fontSize = if (gift && !got) 17.sp else 13.sp, fontWeight = FontWeight.ExtraBold,
                        color = if (got) Color.White else Color(0xFF7E57C2)
                    )
                }
            }
        }
        Text(stringResource(R.string.checkin_streak_hint, cfg.CHECKIN_STREAK_DAYS, cfg.CHECKIN_STREAK_BONUS),
            fontSize = 11.sp, color = Color(0xFF7E57C2), modifier = Modifier.padding(top = 4.dp), textAlign = TextAlign.Center)
    }
}

@Composable
private fun HomeCard(emoji: String, title: String, hint: String, color: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    BoxWithConstraints(
        Modifier.fillMaxWidth().aspectRatio(0.9f).shadow(8.dp, shape).clip(shape)
            .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.2f), color)))
            .clickable(onClick = onClick).padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        // thiết kế cho thẻ rộng ~150dp; thẻ nhỏ hơn (máy 320dp) thì thu nhỏ hình để chữ không bị cắt
        val k = (maxWidth / 150.dp).coerceIn(0.6f, 1.3f)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(80.dp * k).background(Color.White.copy(alpha = 0.28f), CircleShape), contentAlignment = Alignment.Center) {
                Text(emoji, fontSize = 46.sp * k)
            }
            Spacer(Modifier.height(8.dp * k))
            com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                title,
                fontSize = 20.sp * k,
                minFontSize = 11.sp,
                maxLines = 2,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                hint,
                fontSize = 12.sp,
                minFontSize = 9.sp,
                maxLines = 2,
                color = Color.White.copy(alpha = 0.92f),
                textAlign = TextAlign.Center
            )
        }
    }
}
