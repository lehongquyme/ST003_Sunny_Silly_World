package com.tqascend.sunnysillyworld.app.ui.account

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tqascend.sunnysillyworld.app.R
import com.tqascend.sunnysillyworld.app.data.UserException
import com.tqascend.sunnysillyworld.app.data.UserRepo
import com.tqascend.sunnysillyworld.app.ui.base.BaseActivity
import com.tqascend.sunnysillyworld.app.ui.base.open
import com.tqascend.sunnysillyworld.app.util.Analytics
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

private fun Throwable?.res(): Int = (this as? UserException)?.messageRes ?: R.string.err_unknown
/** null = người dùng tự huỷ (không hiện lỗi). */
private fun Throwable?.resOrNull(): Int? = res().takeIf { it != UserRepo.CANCELLED }

/** Đăng nhập Google dùng chung cho màn Đăng nhập / Đăng ký. */
private fun BaseActivity.googleSignIn(users: UserRepo, scope: kotlinx.coroutines.CoroutineScope, setLoading: (Boolean) -> Unit, setError: (Int?) -> Unit) {
    if (!requireOnline()) return   // Google / Firebase cần mạng
    setLoading(true); setError(null)
    scope.launch {
        val r = users.signInWithGoogle(this@googleSignIn)
        setLoading(false)
        if (r.isSuccess) {
            Analytics.log("account_login_google")
            // đăng nhập / đăng ký bằng Google xong → vào thẳng Home (tên + email lấy sẵn từ tài khoản Google)
            goHomeAfterAuth()
        } else setError(r.exceptionOrNull().resOrNull())
    }
}

// ── Đăng nhập ───────────────────────────────────────────────────────────────
@AndroidEntryPoint
class LoginActivity : BaseActivity() {
    @Inject lateinit var users: UserRepo

    @Composable
    override fun ScreenContent() {
        var email by rememberSaveable { mutableStateOf("") }
        var pass by rememberSaveable { mutableStateOf("") }
        var emailErr by remember { mutableStateOf<Int?>(null) }
        var passErr by remember { mutableStateOf<Int?>(null) }
        var error by remember { mutableStateOf<Int?>(null) }
        var loading by remember { mutableStateOf(false) }
        var gLoading by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        fun submit() {
            emailErr = emailError(email); passErr = passwordError(pass); error = null
            if (emailErr != null || passErr != null || loading) return
            if (!requireOnline()) return   // Firebase cần mạng
            loading = true
            scope.launch {
                val r = users.signIn(email, pass)
                loading = false
                if (r.isSuccess) { Analytics.log("account_login"); goHomeAfterAuth() }   // đã có tài khoản → về thẳng Home else error = r.exceptionOrNull().res()
            }
        }
        AccountScaffold(
            stringResource(R.string.acc_login_title), ::finish,
            header = { AccountHeader("🔐", stringResource(R.string.acc_login_desc)) }
        ) {
            AccountField(email, { email = it; emailErr = null }, stringResource(R.string.acc_email), emailErr?.let { stringResource(it) }, KeyboardType.Email)
            AccountField(pass, { pass = it; passErr = null }, stringResource(R.string.acc_password), passErr?.let { stringResource(it) },
                ime = ImeAction.Done, password = true, onDone = ::submit)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                AccountLink(stringResource(R.string.acc_forgot_link)) { open(ForgotPasswordActivity::class.java) { putExtra(EXTRA_EMAIL, email) } }
            }
            ErrorText(error?.let { stringResource(it) })
            AccountButton(stringResource(R.string.acc_login_btn), loading, ::submit)
            OrDivider()
            GoogleButton(gLoading) { if (!loading && !gLoading) googleSignIn(users, scope, { gLoading = it }, { error = it }) }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                AccountLink(stringResource(R.string.acc_no_account)) { open(RegisterActivity::class.java) }
            }
        }
    }

    companion object { const val EXTRA_EMAIL = "email" }
}

// ── Đăng ký ─────────────────────────────────────────────────────────────────
@AndroidEntryPoint
class RegisterActivity : BaseActivity() {
    @Inject lateinit var users: UserRepo

    @Composable
    override fun ScreenContent() {
        var name by rememberSaveable { mutableStateOf("") }
        var email by rememberSaveable { mutableStateOf("") }
        var pass by rememberSaveable { mutableStateOf("") }
        var confirm by rememberSaveable { mutableStateOf("") }
        var nameErr by remember { mutableStateOf<Int?>(null) }
        var emailErr by remember { mutableStateOf<Int?>(null) }
        var passErr by remember { mutableStateOf<Int?>(null) }
        var confirmErr by remember { mutableStateOf<Int?>(null) }
        var error by remember { mutableStateOf<Int?>(null) }
        var loading by remember { mutableStateOf(false) }
        var gLoading by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        fun submit() {
            nameErr = if (name.isBlank()) R.string.err_name_empty else null
            emailErr = emailError(email); passErr = passwordError(pass)
            confirmErr = if (confirm != pass) R.string.err_password_mismatch else null
            error = null
            if (listOf(nameErr, emailErr, passErr, confirmErr).any { it != null } || loading) return
            if (!requireOnline()) return   // Firebase cần mạng
            loading = true
            scope.launch {
                val r = users.signUp(name, email, pass)
                loading = false
                if (r.isSuccess) { Analytics.log("account_register"); goHomeAfterAuth() }   // đăng ký xong → vào thẳng Home else error = r.exceptionOrNull().res()
            }
        }
        AccountScaffold(
            stringResource(R.string.acc_register_title), ::finish,
            header = { AccountHeader("🎉", stringResource(R.string.acc_register_desc)) }
        ) {
            AccountField(name, { name = it.take(40); nameErr = null }, stringResource(R.string.acc_name), nameErr?.let { stringResource(it) })
            AccountField(email, { email = it; emailErr = null }, stringResource(R.string.acc_email), emailErr?.let { stringResource(it) }, KeyboardType.Email)
            AccountField(pass, { pass = it; passErr = null }, stringResource(R.string.acc_password), passErr?.let { stringResource(it) }, password = true)
            AccountField(confirm, { confirm = it; confirmErr = null }, stringResource(R.string.acc_password_confirm), confirmErr?.let { stringResource(it) },
                ime = ImeAction.Done, password = true, onDone = ::submit)
            ErrorText(error?.let { stringResource(it) })
            AccountButton(stringResource(R.string.acc_register_btn), loading, ::submit)
            OrDivider()
            GoogleButton(gLoading) { if (!loading && !gLoading) googleSignIn(users, scope, { gLoading = it }, { error = it }) }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                AccountLink(stringResource(R.string.acc_have_account), ::finish)
            }
        }
    }
}

// ── Quên mật khẩu ───────────────────────────────────────────────────────────
@AndroidEntryPoint
class ForgotPasswordActivity : BaseActivity() {
    @Inject lateinit var users: UserRepo

    @Composable
    override fun ScreenContent() {
        var email by rememberSaveable { mutableStateOf(intent.getStringExtra(LoginActivity.EXTRA_EMAIL).orEmpty()) }
        var emailErr by remember { mutableStateOf<Int?>(null) }
        var error by remember { mutableStateOf<Int?>(null) }
        var sentTo by rememberSaveable { mutableStateOf<String?>(null) }
        var loading by remember { mutableStateOf(false) }
        var gLoading by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        fun submit() {
            emailErr = emailError(email); error = null
            if (emailErr != null || loading) return
            if (!requireOnline()) return   // Firebase cần mạng
            loading = true
            scope.launch {
                val r = users.sendPasswordReset(email)
                loading = false
                if (r.isSuccess) { Analytics.log("account_forgot_password"); sentTo = email.trim() } else error = r.exceptionOrNull().res()
            }
        }
        AccountScaffold(
            stringResource(R.string.acc_forgot_title), ::finish,
            header = { AccountHeader(if (sentTo != null) "📬" else "🔑", stringResource(R.string.acc_forgot_desc)) }
        ) {
            val sent = sentTo
            if (sent != null) {
                Text(stringResource(R.string.acc_forgot_sent, sent), fontSize = 16.sp, color = Color(0xFF2E7D32), textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                AccountButton(stringResource(R.string.acc_back_login), false, ::finish)
            } else {
                AccountField(email, { email = it; emailErr = null }, stringResource(R.string.acc_email), emailErr?.let { stringResource(it) },
                    KeyboardType.Email, ImeAction.Done, onDone = ::submit)
                ErrorText(error?.let { stringResource(it) })
                AccountButton(stringResource(R.string.acc_forgot_btn), loading, ::submit)
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AccountLink(stringResource(R.string.acc_back_login), ::finish)
                }
            }
        }
    }
}
