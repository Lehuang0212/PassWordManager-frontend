package com.lehuang.frontend.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LockReset
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.lehuang.frontend.ui.SyncStatus
import com.lehuang.frontend.ui.components.AppTextField
import com.lehuang.frontend.ui.components.PageTitle
import com.lehuang.frontend.ui.components.PasswordField
import com.lehuang.frontend.ui.components.PrimaryButton
import com.lehuang.frontend.ui.components.SettingsRow
import com.lehuang.frontend.ui.theme.AppSpacing

@Composable
fun SettingsScreen(
    username: String,
    serverUrl: String,
    syncStatus: SyncStatus,
    biometricSupported: Boolean,
    biometricEnabled: Boolean,
    onSync: () -> Unit,
    onBiometricChange: (Boolean) -> Unit,
    onChangeMasterPassword: () -> Unit,
    onChangeAccountPassword: () -> Unit,
    onServerUrl: (String) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editingServer by rememberSaveable { mutableStateOf(false) }
    var serverDraft by rememberSaveable(serverUrl) { mutableStateOf(serverUrl) }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
    ) {
        PageTitle("我的", subtitle = username, modifier = Modifier.padding(AppSpacing.md))
        SettingsSection {
            SettingsRow("立即同步", Icons.Rounded.CloudSync, onSync, value = syncStatus.label())
            HorizontalDivider(Modifier.padding(start = AppSpacing.xl))
            SettingsRow(
                "指纹解锁",
                Icons.Rounded.Fingerprint,
                onClick = { if (biometricSupported) onBiometricChange(!biometricEnabled) },
                trailing = {
                    Switch(
                        checked = biometricEnabled,
                        enabled = biometricSupported,
                        onCheckedChange = onBiometricChange,
                    )
                },
            )
        }
        SectionLabel("安全")
        SettingsSection {
            SettingsRow("修改主密码", Icons.Rounded.Key, onChangeMasterPassword)
            HorizontalDivider(Modifier.padding(start = AppSpacing.xl))
            SettingsRow("修改账号密码", Icons.Rounded.LockReset, onChangeAccountPassword)
        }
        SectionLabel("连接")
        SettingsSection {
            SettingsRow("服务器地址", Icons.Rounded.Language, { editingServer = true }, value = serverUrl)
        }
        SectionLabel("应用")
        SettingsSection {
            SettingsRow("关于", Icons.Rounded.Info, {}, value = "1.0")
            HorizontalDivider(Modifier.padding(start = AppSpacing.xl))
            SettingsRow("退出登录", Icons.AutoMirrored.Rounded.Logout, onLogout)
        }
    }
    if (editingServer) {
        AlertDialog(
            onDismissRequest = { editingServer = false },
            title = { Text("服务器地址") },
            text = { AppTextField(serverDraft, { serverDraft = it }, "Base URL") },
            confirmButton = {
                TextButton(onClick = { onServerUrl(serverDraft); editingServer = false }) { Text("保存") }
            },
            dismissButton = { TextButton(onClick = { editingServer = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun SettingsSection(content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface), content = { content() })
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = AppSpacing.md, top = AppSpacing.lg, bottom = AppSpacing.sm),
    )
}

private fun SyncStatus.label() = when (this) {
    SyncStatus.Synced -> "已同步"
    SyncStatus.Pending -> "待同步"
    SyncStatus.Syncing -> "同步中"
    SyncStatus.Conflict -> "有冲突"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangeMasterPasswordScreen(
    busy: Boolean,
    onBack: () -> Unit,
    onChange: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    PasswordChangeTemplate("修改主密码", busy, onBack, onChange, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangeAccountPasswordScreen(
    busy: Boolean,
    onBack: () -> Unit,
    onChange: (String, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    PasswordChangeTemplate("修改账号密码", busy, onBack, onChange, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PasswordChangeTemplate(
    title: String,
    busy: Boolean,
    onBack: () -> Unit,
    onChange: (String, String, String) -> Unit,
    modifier: Modifier,
) {
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    Scaffold(
        modifier = modifier,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).imePadding().padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            PasswordField(old, { old = it }, "当前密码")
            PasswordField(new, { new = it }, "新密码")
            PasswordField(confirmation, { confirmation = it }, "确认新密码")
            PrimaryButton("确认修改", { onChange(old, new, confirmation) }, loading = busy)
        }
    }
}
