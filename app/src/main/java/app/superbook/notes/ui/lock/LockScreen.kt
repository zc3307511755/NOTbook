package app.superbook.notes.ui.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity

@Composable
fun LockScreen(
    biometricEnabled: Boolean,
    onUnlock: suspend (String) -> Boolean,
    onBiometricUnlock: () -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val activity = LocalContext.current as? FragmentActivity
    val biometricAvailable = activity != null && biometricEnabled && BiometricUnlock.available(activity)
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Superbook 已锁定", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("输入应用密码继续", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = { pin = it; error = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("密码") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (pin.isNotBlank() && !busy) busy = true }),
            singleLine = true,
        )
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(error!!, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { busy = true },
            enabled = pin.isNotBlank() && !busy,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("解锁") }
        if (biometricAvailable) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    BiometricUnlock.prompt(
                        activity = activity!!,
                        onSuccess = onBiometricUnlock,
                        onError = { error = it },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("使用指纹或面容解锁") }
            Spacer(Modifier.height(8.dp))
            Text(
                "生物识别由系统管理，应用不会读取指纹或面容数据。失败时仍可用密码解锁。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        } else if (biometricEnabled) {
            Spacer(Modifier.height(12.dp))
            Text(
                "当前设备无法使用生物识别，请输入密码。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        androidx.compose.runtime.LaunchedEffect(busy) {
            if (!busy) return@LaunchedEffect
            val ok = onUnlock(pin)
            if (!ok) error = "密码不正确"
            busy = false
        }
    }
}
