package com.tqascend.sunnysillyworld.app.ui.jump

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.model.Animals
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.base.open
import com.tqascend.sunnysillyworld.app.ui.common.AppBarShell
import com.tqascend.sunnysillyworld.app.ui.common.AppBarTitle
import com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText
import androidx.compose.ui.text.style.TextAlign
import com.tqascend.sunnysillyworld.app.ui.common.BackButton
import dagger.hilt.android.AndroidEntryPoint
import com.tqascend.sunnysillyworld.app.util.Analytics

/** Danh sách bạn thú; chọn xong thì chuyển sang màn chơi. */
@AndroidEntryPoint
class JumpSelectActivity : com.tqascend.sunnysillyworld.app.ui.base.BaseActivity() {
    override val nativeCollapId: Int = R.string.native_cl_jump
    @Composable
    override fun ScreenContent() {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF81C784), Color(0xFFE8F5E9))))
                .safeDrawingPadding().padding(horizontal = 12.dp),
            contentAlignment = Alignment.TopCenter
        ) {
          // tablet: nhiều cột hơn để ô không bị to quá cỡ
          val cols = when { maxWidth >= 840.dp -> 6; maxWidth >= 600.dp -> 5; else -> 3 }
          Column(Modifier.widthIn(max = 960.dp).fillMaxSize()) {
            com.tqascend.sunnysillyworld.app.ui.common.AppBarShell(
                left = {
                    com.tqascend.sunnysillyworld.app.ui.common.BackButton(
                        ::finish
                    )
                },
                center = {
                    com.tqascend.sunnysillyworld.app.ui.common.AppBarTitle(
                        stringResource(R.string.choose_animal),
                        Color(0xFF1B5E20)
                    )
                })
            LazyVerticalGrid(
                GridCells.Fixed(cols), Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
            ) {
                items(com.tqascend.sunnysillyworld.app.model.Animals.all, key = { it.id }) { a ->
                    Column(
                        Modifier.aspectRatio(0.9f).shadow(4.dp, RoundedCornerShape(22.dp)).background(Color.White, RoundedCornerShape(22.dp))
                            .clip(RoundedCornerShape(22.dp))
                            .clickable {
                                com.tqascend.sunnysillyworld.app.util.Analytics.log("jump_pick_${a.id}", a.id)
                                // hiện inter rồi mới vào màn chơi (giống Home khi vào game)
                                showInter { open(JumpActivity::class.java) { putExtra(JumpActivity.EXTRA_ANIMAL, a.id) } }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                    ) {
                        Text(a.emoji, fontSize = 44.sp)
                        com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText(
                            stringResource(a.nameRes),
                            Modifier.padding(horizontal = 4.dp),
                            fontSize = 15.sp,
                            minFontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2E7D32),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
          }
        }
    }
}
