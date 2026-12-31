package com.tqascend.sunnysillyworld.app.ui.account

import android.app.Activity
import android.app.DatePickerDialog
import android.os.Bundle
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.data.UserException
import com.tqascend.sunnysillyworld.app.data.UserProfile
import com.tqascend.sunnysillyworld.app.data.UserRepo
import com.tqascend.sunnysillyworld.app.model.Animals
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.base.open
import com.tqascend.sunnysillyworld.app.ui.common.AutoSizeText
import com.tqascend.sunnysillyworld.app.ui.common.UserAvatar
import com.tqascend.sunnysillyworld.app.util.Analytics
import com.tqascend.sunnysillyworld.app.util.loadSquareImage
import com.tqascend.sunnysillyworld.app.util.pickImageIntent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Calendar
import java.util.TimeZone
import javax.inject.Inject

/** Màn sửa thông tin người dùng (mở từ avatar ở Home). Chưa đăng nhập thì chuyển sang màn Đăng nhập. */
@AndroidEntryPoint
class ProfileActivity : BaseActivity() {
    @Inject lateinit var users: UserRepo

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!users.isLoggedIn) open(LoginActivity::class.java, finishSelf = true)
    }

    @Composable
    override fun ScreenContent() {
        val profile by users.profile.collectAsStateWithLifecycle()
        ProfileScreen(profile, users, onBack = ::finish, onLoggedOut = ::finish, onSaved = ::goHome)
    }

    /** Lưu hồ sơ xong (sau đăng nhập / sau khi sửa) → về thẳng màn Home (đóng các màn tài khoản / game phía trên). */
    private fun goHome() {
        startActivity(Intent(this, com.tqascend.sunnysillyworld.app.ui.home.HomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}

private val emojiChoices = Animals.all.map { it.emoji } + listOf("🦄", "🐲", "🦁", "🐧", "🐙", "🦋")

@Composable
private fun ProfileScreen(profile: UserProfile?, users: UserRepo, onBack: () -> Unit, onLoggedOut: () -> Unit, onSaved: () -> Unit) {
    val ctx = LocalContext.current
    val net = com.tqascend.sunnysillyworld.app.util.Net
    val whenOnline = net.LocalWhenOnline.current
    val scope = rememberCoroutineScope()
    // bản nháp đang sửa; nhận dữ liệu mới từ server cho tới khi người dùng bắt đầu sửa
    var form by remember { mutableStateOf<UserProfile?>(null) }
    var dirty by remember { mutableStateOf(false) }
    LaunchedEffect(profile) { if (!dirty && profile != null) form = profile }
    fun edit(f: (UserProfile) -> UserProfile) { form = form?.let(f); dirty = true }

    var nameErr by remember { mutableStateOf<Int?>(null) }
    var phoneErr by remember { mutableStateOf<Int?>(null) }
    var error by remember { mutableStateOf<Int?>(null) }
    var saving by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<Int?>(null) }


    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data
        if (res.resultCode == Activity.RESULT_OK && uri != null) scope.launch {
            loadSquareImage(ctx, uri, 256)?.let { img ->
                val b64 = UserRepo.encodeAvatar(img)
                edit { it.copy(avatarPhoto = b64) }
            }
        }
    }

    fun save() {
        val f = form ?: return
        nameErr = if (f.name.isBlank()) R.string.err_name_empty else null
        phoneErr = f.phone?.trim()?.takeIf { it.isNotEmpty() && !Regex("^\\+?[0-9 ]{8,15}$").matches(it) }?.let { R.string.err_phone_invalid }
        error = null
        if (nameErr != null || phoneErr != null || saving) return
        if (!net.isOnline(ctx)) { whenOnline { }; return }   // lưu lên Firebase cần mạng
        saving = true
        scope.launch {
            val r = users.save(f)
            saving = false
            if (r.isSuccess) {
                dirty = false
                Analytics.log("account_profile_save")
                Toast.makeText(ctx, ctx.getString(R.string.acc_saved), Toast.LENGTH_SHORT).show()
                onSaved()
            } else error = (r.exceptionOrNull() as? UserException)?.messageRes ?: R.string.err_unknown
        }
    }

    AccountScaffold(
        stringResource(R.string.acc_title), onBack,
        header = {
            Box(Modifier.shadow(14.dp, CircleShape).background(Color.White, CircleShape).padding(4.dp)) {
                UserAvatar(
                    form,
                    104.dp
                )
            }
            Spacer(Modifier.height(8.dp))
            AutoSizeText(
                form?.email.orEmpty(),
                fontSize = 15.sp,
                minFontSize = 11.sp,
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
        }
    ) {
        val f = form ?: return@AccountScaffold
        // ảnh đại diện: ảnh từ máy hoặc emoji bạn thú
        Text(stringResource(R.string.acc_avatar), fontWeight = FontWeight.Bold, color = Color(0xFF455A64))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            item {
                Box(
                    Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFFFFCA28)).clickable { picker.launch(
                        pickImageIntent()
                    ) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) { Text("📷 " + stringResource(R.string.acc_avatar_photo), fontWeight = FontWeight.Bold, color = Color(0xFF4E342E), maxLines = 1) }
            }
            items(emojiChoices) { e ->
                val on = f.avatarPhoto == null && f.avatarEmoji == e
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(Color(0xFFFFF3E0))
                        .border(BorderStroke(if (on) 3.dp else 0.dp, if (on) AccOrange else Color.Transparent), CircleShape)
                        .clickable { edit { it.copy(avatarEmoji = e, avatarPhoto = null) } },
                    contentAlignment = Alignment.Center
                ) { Text(e, fontSize = 26.sp) }
            }
        }

        AccountField(f.name, { v -> edit { it.copy(name = v.take(40)) }; nameErr = null }, stringResource(R.string.acc_name), nameErr?.let { stringResource(it) })
        AccountField(f.email, {}, stringResource(R.string.acc_email), enabled = false)

        // ngày sinh: mở lịch chọn ngày
        val birthLabel = f.birthDate?.let { ms ->
            val date = DateFormat.getDateInstance(DateFormat.MEDIUM).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(ms)
            "$date  ·  " + stringResource(R.string.acc_age, ageOf(ms))
        } ?: stringResource(R.string.acc_birth_pick)
        Column {
            Text(stringResource(R.string.acc_birth), fontWeight = FontWeight.Bold, color = Color(0xFF455A64))
            Spacer(Modifier.height(6.dp))
            Text(
                "🎂  $birthLabel", fontSize = 16.sp, color = if (f.birthDate == null) Color(0xFF9E9E9E) else Color(0xFF263238),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.dp, Color(0xFFB0BEC5), RoundedCornerShape(16.dp))
                    .clickable {
                        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { f.birthDate?.let { timeInMillis = it } ?: add(Calendar.YEAR, -6) }
                        DatePickerDialog(ctx, { _, y, m, d ->
                            val ms = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { clear(); set(y, m, d) }.timeInMillis
                            edit { it.copy(birthDate = ms) }
                        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).apply {
                            datePicker.maxDate = System.currentTimeMillis()
                        }.show()
                    }
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            )
        }

        // giới tính
        Column {
            Text(stringResource(R.string.acc_gender), fontWeight = FontWeight.Bold, color = Color(0xFF455A64))
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("male" to ("👦" to R.string.acc_gender_male), "female" to ("👧" to R.string.acc_gender_female), "other" to ("🧒" to R.string.acc_gender_other))
                    .forEach { (key, v) ->
                        val on = f.gender == key
                        Box(
                            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (on) AccOrange else Color(0xFFF5F5F5))
                                .clickable { edit { it.copy(gender = if (on) null else key) } },
                            contentAlignment = Alignment.Center
                        ) {
                            AutoSizeText(
                                "${v.first} ${stringResource(v.second)}",
                                Modifier.padding(horizontal = 6.dp),
                                fontSize = 15.sp,
                                minFontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (on) Color.White else Color(0xFF455A64)
                            )
                        }
                    }
            }
        }

        AccountField(
            f.phone.orEmpty(), { v -> edit { it.copy(phone = v.filter { c -> c.isDigit() || c == '+' || c == ' ' }.take(20)) }; phoneErr = null },
            stringResource(R.string.acc_phone) + " " + stringResource(R.string.acc_optional), phoneErr?.let { stringResource(it) },
            KeyboardType.Phone, ImeAction.Done, onDone = ::save
        )
        ErrorText(error?.let { stringResource(it) })
        AccountButton(stringResource(R.string.acc_save), saving, ::save)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            AccountLink("🚪 " + stringResource(R.string.acc_logout)) { confirmLogout = true }
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(onClick = { deleteError = null; confirmDelete = true }) {
                Text(stringResource(R.string.acc_delete), color = Color(0xFFD32F2F))
            }
        }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { if (!deleting) { confirmDelete = false; deletePassword = ""; deleteError = null } },
        title = { Text(stringResource(R.string.acc_delete)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.acc_delete_warning))
                if (users.deletionNeedsPassword) {
                    androidx.compose.material3.OutlinedTextField(
                        value = deletePassword, onValueChange = { deletePassword = it },
                        label = { Text(stringResource(R.string.acc_password)) }, singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Password),
                        enabled = !deleting
                    )
                } else Text(stringResource(R.string.acc_delete_google))
                deleteError?.let { Text(stringResource(it), color = Color(0xFFD32F2F)) }
            }
        },
        confirmButton = {
            TextButton(enabled = !deleting && (!users.deletionNeedsPassword || deletePassword.isNotEmpty()), onClick = {
                // ctx là LocaleContext (ContextWrapper) bọc Activity → phải tháo lớp bọc mới lấy được Activity
                val activity = generateSequence(ctx) { (it as? android.content.ContextWrapper)?.baseContext }
                    .filterIsInstance<Activity>().firstOrNull()
                if (activity == null) { deleteError = R.string.err_unknown }
                else if (!net.isOnline(ctx)) whenOnline { }   // xoá tài khoản cần mạng
                else {
                    deleting = true
                    deleteError = null
                    scope.launch {
                        val result = users.deleteAccount(activity, deletePassword)
                        deletePassword = ""
                        deleting = false
                        if (result.isSuccess) {
                            confirmDelete = false
                            Toast.makeText(ctx, R.string.acc_deleted, Toast.LENGTH_LONG).show()
                            onLoggedOut()
                        } else {
                            val res = (result.exceptionOrNull() as? UserException)?.messageRes
                            if (res != UserRepo.CANCELLED) deleteError = res ?: R.string.err_unknown
                        }
                    }
                }
            }) { Text(stringResource(if (deleting) R.string.acc_deleting else R.string.acc_delete), color = Color(0xFFD32F2F)) }
        },
        dismissButton = {
            TextButton(enabled = !deleting, onClick = { confirmDelete = false; deletePassword = ""; deleteError = null }) {
                Text(stringResource(R.string.cancel))
            }
        }
    )

    if (confirmLogout) AlertDialog(
        onDismissRequest = { confirmLogout = false },
        text = { Text(stringResource(R.string.acc_logout_confirm)) },
        confirmButton = {
            TextButton(onClick = { confirmLogout = false; Analytics.log("account_logout"); users.signOut(); onLoggedOut() }) {
                Text(stringResource(R.string.acc_logout), color = Color(0xFFD32F2F))
            }
        },
        dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(stringResource(R.string.cancel)) } }
    )
}

private fun ageOf(birthMs: Long): Int {
    val b = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = birthMs }
    val now = Calendar.getInstance()
    var age = now.get(Calendar.YEAR) - b.get(Calendar.YEAR)
    if (now.get(Calendar.DAY_OF_YEAR) < b.get(Calendar.DAY_OF_YEAR)) age--
    return age.coerceAtLeast(0)
}
