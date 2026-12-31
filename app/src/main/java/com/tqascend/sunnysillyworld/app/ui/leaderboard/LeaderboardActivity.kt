package com.tqascend.sunnysillyworld.app.ui.leaderboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.data.LeaderEntry
import com.tqascend.sunnysillyworld.app.data.LeaderboardApi
import com.tqascend.sunnysillyworld.app.data.Top3State
import com.tqascend.sunnysillyworld.app.data.UserRepo
import com.tqascend.sunnysillyworld.app.ui.account.AccountHeader
import com.tqascend.sunnysillyworld.app.ui.account.AccountScaffold
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Bảng xếp hạng Top 50 theo tổng điểm: hạng 1–3 có huy chương, 4–50 chỉ có số thứ tự. */
@AndroidEntryPoint
class LeaderboardActivity : BaseActivity() {
    @Inject lateinit var api: LeaderboardApi
    @Inject lateinit var users: UserRepo

    @Composable
    override fun ScreenContent() {
        var state by remember { mutableStateOf<Top3State>(Top3State.Loading) }
        val scope = rememberCoroutineScope()
        fun load() { state = Top3State.Loading; scope.launch { state = api.top(LIMIT) } }
        // mở màn / có mạng lại → tải; đang mất mạng thì báo lỗi + nút Thử lại (bấm sẽ hiện hộp thoại bật mạng)
        val online = com.tqascend.sunnysillyworld.app.util.Net.LocalOnline.current
        LaunchedEffect(online) { if (online && state !is Top3State.Loaded) load() else if (!online && state is Top3State.Loading) state = Top3State.Error }
        val me by users.profile.collectAsStateWithLifecycle()

        AccountScaffold(
            stringResource(R.string.top50_title), ::finish,
            header = { AccountHeader("🏆", stringResource(R.string.top50_desc)) }
        ) {
            when (val s = state) {
                Top3State.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                Top3State.Error -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.top3_error), color = Color(0xFFD32F2F), textAlign = TextAlign.Center)
                    TextButton(onClick = { whenOnline { load() } }) { Text(stringResource(R.string.top3_retry)) }
                }
                is Top3State.Loaded -> {
                    if (s.list.isEmpty()) Text(stringResource(R.string.top50_empty), color = Color(0xFF757575),
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(16.dp))
                    s.list.forEachIndexed { i, e -> RankRow(i + 1, e, mine = me?.uid != null && e.id == me?.uid) }
                    if (s.demo) Text(stringResource(R.string.top3_demo), fontSize = 11.sp, color = Color(0xFF9E9E9E))
                }
            }
        }
    }

    companion object { const val LIMIT = 50 }
}

private val medals = listOf(
    Triple("🥇", Color(0xFFFFECB3), Color(0xFFFFB300)),
    Triple("🥈", Color(0xFFF1F3F5), Color(0xFFB0BEC5)),
    Triple("🥉", Color(0xFFFBE9E7), Color(0xFFD7A07B))
)

@Composable
private fun RankRow(rank: Int, e: LeaderEntry, mine: Boolean) {
    val medal = medals.getOrNull(rank - 1)
    val shape = RoundedCornerShape(18.dp)
    val bg = when { medal != null -> medal.second; mine -> Color(0xFFE8F5E9); else -> Color.White }
    Row(
        Modifier.fillMaxWidth().shadow(if (medal != null) 4.dp else 1.dp, shape).background(bg, shape)
            .then(if (mine) Modifier.border(2.dp, Color(0xFF43A047), shape) else if (medal != null) Modifier.border(1.5.dp, medal.third, shape) else Modifier)
            .padding(horizontal = 14.dp, vertical = if (medal != null) 14.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // hạng 1–3: huy chương; 4–50: số thứ tự
        Box(Modifier.width(44.dp), contentAlignment = Alignment.Center) {
            if (medal != null) Text(medal.first, fontSize = if (rank == 1) 32.sp else 28.sp)
            else Box(Modifier.size(32.dp).background(Color(0xFFEDE7F6), CircleShape), contentAlignment = Alignment.Center) {
                Text("$rank", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF5E35B1))
            }
        }
        Spacer(Modifier.width(8.dp))
        e.emoji?.let { Text(it, fontSize = 20.sp); Spacer(Modifier.width(6.dp)) }
        Text(
            e.name + if (mine) " (${stringResource(R.string.top_you)})" else "",
            Modifier.weight(1f), fontSize = if (medal != null) 17.sp else 15.sp,
            fontWeight = if (medal != null || mine) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = Color(0xFF3E2723), maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        Text("${e.score}", fontSize = if (medal != null) 18.sp else 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFE65100))
    }
}
