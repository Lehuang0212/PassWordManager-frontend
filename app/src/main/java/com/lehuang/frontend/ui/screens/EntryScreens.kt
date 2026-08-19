package com.lehuang.frontend.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import com.lehuang.frontend.model.VaultEntry
import com.lehuang.frontend.ui.components.AppTextField
import com.lehuang.frontend.ui.components.PageTitle
import com.lehuang.frontend.ui.components.PasswordField
import com.lehuang.frontend.ui.components.PrimaryButton
import com.lehuang.frontend.ui.theme.AppSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    entry: VaultEntry,
    biometricEnabled: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onBiometricVerify: ((Boolean) -> Unit) -> Unit,
    onMasterVerify: (String, (Boolean) -> Unit) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var revealed by remember(entry.id) { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    val context = LocalContext.current
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    Scaffold(
        modifier = modifier,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(entry.title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") } },
                actions = { if (revealed) IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, "编辑") } },
            )
        },
    ) { padding ->
        if (!revealed) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(AppSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                PageTitle("验证后查看", modifier = Modifier.padding(vertical = AppSpacing.lg))
                PasswordField(password, { password = it }, "主密码")
                PrimaryButton("验证", { onMasterVerify(password) { revealed = it } }, modifier = Modifier.padding(top = AppSpacing.md))
                if (biometricEnabled) TextButton(onClick = { onBiometricVerify { revealed = it } }) {
                    Icon(Icons.Rounded.Fingerprint, contentDescription = null)
                    Text("使用指纹")
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = AppSpacing.md),
            ) {
                SensitiveRow("账号", entry.username) { clipboard.setPrimaryClip(sensitiveClip("账号", entry.username)); onMessage("账号已复制") }
                SensitiveRow("密码", entry.password) { clipboard.setPrimaryClip(sensitiveClip("密码", entry.password)); onMessage("密码已复制") }
                SensitiveRow("验证手机", entry.verifyPhone) { clipboard.setPrimaryClip(sensitiveClip("验证手机", entry.verifyPhone)); onMessage("手机已复制") }
                SensitiveRow("验证邮箱", entry.verifyEmail) { clipboard.setPrimaryClip(sensitiveClip("验证邮箱", entry.verifyEmail)); onMessage("邮箱已复制") }
                SensitiveRow("分类", entry.category, copyable = false)
                SensitiveRow("备注", entry.notes, copyable = false)
            }
        }
    }
}

private fun sensitiveClip(label: String, value: String): ClipData =
    ClipData.newPlainText(label, value).apply {
        description.extras = PersistableBundle().apply {
            putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
    }

@Composable
private fun SensitiveRow(label: String, value: String, copyable: Boolean = true, onCopy: () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value.ifBlank { "未填写" }, style = MaterialTheme.typography.bodyLarge)
        }
        if (copyable && value.isNotBlank()) IconButton(onClick = onCopy) { Icon(Icons.Rounded.ContentCopy, "复制$label") }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryEditorScreen(
    existing: VaultEntry?,
    onBack: () -> Unit,
    onSave: (VaultEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    var title by remember(existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var username by remember(existing?.id) { mutableStateOf(existing?.username.orEmpty()) }
    var password by remember(existing?.id) { mutableStateOf(existing?.password.orEmpty()) }
    var phone by remember(existing?.id) { mutableStateOf(existing?.verifyPhone.orEmpty()) }
    var email by remember(existing?.id) { mutableStateOf(existing?.verifyEmail.orEmpty()) }
    var notes by remember(existing?.id) { mutableStateOf(existing?.notes.orEmpty()) }
    var category by remember(existing?.id) { mutableStateOf(existing?.category.orEmpty()) }
    Scaffold(
        modifier = modifier,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(if (existing == null) "添加账密" else "编辑账密") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回") } },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).imePadding().padding(AppSpacing.md),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            AppTextField(title, { title = it }, "平台名称")
            AppTextField(username, { username = it }, "账号")
            PasswordField(password, { password = it }, "密码")
            AppTextField(phone, { phone = it }, "验证手机", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            AppTextField(email, { email = it }, "验证邮箱", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            AppTextField(category, { category = it }, "分类")
            AppTextField(notes, { notes = it }, "备注", singleLine = false, minLines = 3)
            PrimaryButton(
                text = "保存",
                onClick = {
                    onSave(
                        (existing ?: VaultEntry(title = title, username = username, password = password)).copy(
                            title = title,
                            username = username,
                            password = password,
                            verifyPhone = phone,
                            verifyEmail = email,
                            notes = notes,
                            category = category,
                        ),
                    )
                },
                modifier = Modifier.padding(top = AppSpacing.sm),
            )
        }
    }
}
