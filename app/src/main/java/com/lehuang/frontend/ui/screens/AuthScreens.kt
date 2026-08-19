package com.lehuang.frontend.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import com.lehuang.frontend.ui.components.AppTextField
import com.lehuang.frontend.ui.components.PageTitle
import com.lehuang.frontend.ui.components.PasswordField
import com.lehuang.frontend.ui.components.PrimaryButton
import com.lehuang.frontend.ui.theme.AppSpacing

@Composable
fun LoginScreen(
    busy: Boolean,
    initialUsername: String,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var registering by rememberSaveable { mutableStateOf(false) }
    var username by rememberSaveable(initialUsername) { mutableStateOf(initialUsername) }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        Spacer(Modifier.weight(0.25f))
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        PageTitle(if (registering) "创建账号" else "欢迎回来", subtitle = "密码库")
        AppTextField(username, { username = it }, "用户名", leadingIcon = Icons.Rounded.AccountCircle)
        PasswordField(password, { password = it }, "账号密码")
        if (registering) PasswordField(confirmation, { confirmation = it }, "确认账号密码")
        PrimaryButton(
            text = if (registering) "注册" else "登录",
            loading = busy,
            onClick = {
                if (registering) onRegister(username, password, confirmation) else onLogin(username, password)
            },
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = { registering = !registering; confirmation = "" }) {
                Text(if (registering) "已有账号，去登录" else "没有账号，去注册")
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
fun MasterPasswordSetupScreen(
    busy: Boolean,
    biometricSupported: Boolean,
    onSetup: (String, String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var enableBiometric by rememberSaveable { mutableStateOf(biometricSupported) }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        PageTitle("设置主密码")
        PasswordField(password, { password = it }, "主密码")
        PasswordField(confirmation, { confirmation = it }, "确认主密码")
        if (biometricSupported) {
            androidx.compose.material3.ListItem(
                headlineContent = { Text("启用指纹解锁") },
                leadingContent = { Icon(Icons.Rounded.Fingerprint, contentDescription = null) },
                trailingContent = {
                    androidx.compose.material3.Switch(checked = enableBiometric, onCheckedChange = { enableBiometric = it })
                },
            )
        }
        PrimaryButton("创建密码库", { onSetup(password, confirmation, enableBiometric) }, loading = busy)
    }
}

@Composable
fun UnlockScreen(
    username: String,
    busy: Boolean,
    biometricEnabled: Boolean,
    onUnlock: (String) -> Unit,
    onBiometric: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var password by remember { mutableStateOf("") }
    Column(
        modifier = modifier.fillMaxSize().imePadding().padding(AppSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        PageTitle("解锁密码库", subtitle = username, modifier = Modifier.padding(vertical = AppSpacing.lg))
        PasswordField(
            password,
            { password = it },
            "主密码",
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        )
        PrimaryButton("解锁", { onUnlock(password) }, loading = busy, modifier = Modifier.padding(top = AppSpacing.md))
        if (biometricEnabled) {
            TextButton(onClick = onBiometric, modifier = Modifier.padding(top = AppSpacing.sm)) {
                Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                Text("使用指纹")
            }
        }
        TextButton(onClick = onLogout) { Text("退出账号") }
    }
}
