package app.superbook.notes.ui.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.superbook.notes.AppContainer
import app.superbook.notes.account.AccountException
import app.superbook.notes.account.AccountState
import app.superbook.notes.account.AccountValidation
import app.superbook.notes.ui.components.SecondaryScaffold
import kotlinx.coroutines.launch

@Composable
fun AccountScreen(container: AppContainer, onBack: () -> Unit) {
    val account by container.account.state.collectAsState(initial = AccountState())
    SecondaryScaffold(title = if (account.signedIn) "账号" else "登录", onBack = onBack) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (account.signedIn) {
                SignedInPane(
                    email = account.email.orEmpty(),
                    onChangePassword = { password -> container.account.changePassword(password) },
                    onSignOut = { container.account.signOut() },
                    onDone = onBack,
                )
            } else {
                AuthForm(container = container, onDone = onBack)
            }
        }
    }
}

@Composable
private fun SignedInPane(
    email: String,
    onChangePassword: suspend (String) -> Unit,
    onSignOut: suspend () -> Unit,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    Text("已登录", style = MaterialTheme.typography.titleMedium)
    Text(email, style = MaterialTheme.typography.bodyLarge)
    Text(
        "登录不会同步笔记。笔记仍保存在本机。云同步尚未开放，登录只用于账号，不会上传笔记正文或附件。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text("修改密码", style = MaterialTheme.typography.titleSmall)
    Text(
        "修改密码需要当前登录状态，不发送邮件。本应用没有忘记密码入口。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(
        value = newPassword,
        onValueChange = { newPassword = it; error = null; status = null },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("新密码") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
    OutlinedTextField(
        value = confirmPassword,
        onValueChange = { confirmPassword = it; error = null; status = null },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("确认新密码") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
    Button(
        onClick = {
            val passwordError = AccountValidation.passwordError(newPassword)
            val confirmError = AccountValidation.confirmError(newPassword, confirmPassword)
            val first = passwordError ?: confirmError
            if (first != null) {
                error = first
                return@Button
            }
            if (busy) return@Button
            busy = true
            scope.launch {
                runCatching { onChangePassword(newPassword) }
                    .onSuccess {
                        newPassword = ""
                        confirmPassword = ""
                        status = "密码已修改"
                    }
                    .onFailure { error = it.message ?: "无法修改密码" }
                busy = false
            }
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("保存新密码") }
    if (status != null) Text(status!!, color = MaterialTheme.colorScheme.primary)
    if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
    Button(
        onClick = {
            if (busy) return@Button
            busy = true
            scope.launch {
                runCatching { onSignOut() }
                    .onSuccess { onDone() }
                    .onFailure { error = it.message ?: "无法退出登录" }
                busy = false
            }
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("退出登录") }
}

@Composable
private fun AuthForm(container: AppContainer, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var register by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    Text(
        "登录是可选的。不登录也可以继续使用本机笔记。登录不会同步笔记，也不会上传笔记正文或附件。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !register, onClick = { register = false; error = null }, label = { Text("登录") })
        FilterChip(selected = register, onClick = { register = true; error = null }, label = { Text("注册") })
    }
    OutlinedTextField(
        value = email,
        onValueChange = { email = it; error = null },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("邮箱") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
    )
    OutlinedTextField(
        value = password,
        onValueChange = { password = it; error = null },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("密码") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
    if (register) {
        OutlinedTextField(
            value = confirm,
            onValueChange = { confirm = it; error = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("确认密码") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
    }
    if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
    Button(
        onClick = {
            val emailError = AccountValidation.emailError(email)
            val passwordError = AccountValidation.passwordError(password)
            val confirmError = if (register) AccountValidation.confirmError(password, confirm) else null
            val first = emailError ?: passwordError ?: confirmError
            if (first != null) {
                error = first
                return@Button
            }
            if (busy) return@Button
            busy = true
            scope.launch {
                runCatching {
                    if (register) container.account.signUp(email, password)
                    else container.account.signIn(email, password)
                }.onSuccess {
                    password = ""
                    confirm = ""
                    onDone()
                }.onFailure { thrown ->
                    error = (thrown as? AccountException)?.message
                        ?: thrown.message
                        ?: "无法完成账号操作，请稍后重试"
                }
                busy = false
            }
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (register) "注册并登录" else "登录") }
    TextButton(
        onClick = { register = !register; error = null },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(if (register) "已有账号？登录" else "还没有账号？注册") }
}
