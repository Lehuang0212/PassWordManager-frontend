package com.lehuang.frontend.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.core.net.toUri
import com.lehuang.frontend.data.repo.ApiException
import com.lehuang.frontend.data.repo.AuthenticationExpiredException
import com.lehuang.frontend.data.repo.SaveResult
import com.lehuang.frontend.data.repo.SyncResult
import com.lehuang.frontend.data.repo.VaultRepository
import com.lehuang.frontend.model.UnlockedVault
import com.lehuang.frontend.model.Vault
import com.lehuang.frontend.model.VaultEntry
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant

enum class AppGate { Login, Loading, Setup, Locked, Main }
enum class SyncStatus { Synced, Pending, Syncing, Conflict }

data class AppUiState(
    val gate: AppGate = AppGate.Loading,
    val username: String = "",
    val entries: List<VaultEntry> = emptyList(),
    val syncStatus: SyncStatus = SyncStatus.Synced,
    val busy: Boolean = false,
    val conflictVersion: Int? = null,
    val biometricAvailable: Boolean = false,
    val serverUrl: String = "",
)

sealed interface AppEvent {
    data class Message(val text: String) : AppEvent
}

class AppViewModel(private val repository: VaultRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(
        AppUiState(
            username = repository.store.username,
            serverUrl = repository.store.serverUrl,
            syncStatus = if (repository.store.dirty) SyncStatus.Pending else SyncStatus.Synced,
            biometricAvailable = repository.store.biometricMaterial() != null,
        ),
    )
    val uiState = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<AppEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private var unlocked: UnlockedVault? = null

    init {
        if (repository.store.token.isNullOrBlank()) {
            _uiState.update { it.copy(gate = AppGate.Login) }
        } else {
            prepareExistingSession()
        }
    }

    fun register(username: String, password: String, confirmation: String) {
        if (!validateCredentials(username, password)) return
        if (password != confirmation) return message("两次输入的账号密码不一致")
        launchBusy {
            repository.register(username, password)
            applySyncResult(repository.login(username, password))
            _uiState.update {
                it.copy(
                    username = repository.store.username,
                    serverUrl = repository.store.serverUrl,
                )
            }
            message("注册成功")
        }
    }

    fun login(username: String, password: String) {
        if (!validateCredentials(username, password)) return
        launchBusy {
            applySyncResult(repository.login(username, password))
            _uiState.update {
                it.copy(
                    username = repository.store.username,
                    serverUrl = repository.store.serverUrl,
                    biometricAvailable = repository.store.biometricMaterial() != null,
                )
            }
        }
    }

    fun setupMasterPassword(password: String, confirmation: String, onReady: (Boolean) -> Unit) {
        if (!validateMasterPassword(password, confirmation)) return
        launchBusy {
            val result = repository.setupMasterPassword(password)
            applySaveResult(result)
            onReady(true)
        }
    }

    fun unlock(password: String) {
        if (password.isBlank()) return message("请输入主密码")
        launchBusy {
            setUnlocked(repository.unlock(password))
        }
    }

    fun unlockWithBiometricKey(key: ByteArray) {
        launchBusy {
            try {
                setUnlocked(repository.unlockWithKey(key))
            } finally {
                key.fill(0)
            }
        }
    }

    fun verifyMasterPassword(password: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val result = runCatching { repository.verifyMasterPassword(password) }.getOrDefault(false)
            if (!result) message("主密码错误")
            onResult(result)
        }
    }

    fun currentKeyCopy(): ByteArray? = unlocked?.key?.copyOf()

    fun saveBiometricMaterial(wrappedKey: ByteArray, iv: ByteArray) {
        repository.store.saveBiometricMaterial(wrappedKey, iv)
        _uiState.update { it.copy(biometricAvailable = true) }
        message("指纹解锁已开启")
    }

    fun disableBiometrics() {
        repository.disableBiometrics()
        _uiState.update { it.copy(biometricAvailable = false) }
        message("指纹解锁已关闭")
    }

    fun biometricMaterial() = repository.store.biometricMaterial()

    fun biometricKeyStore() = repository.biometricKeyStore

    fun upsertEntry(entry: VaultEntry, onSaved: () -> Unit) {
        val session = unlocked ?: return
        val now = Instant.now().toString()
        val existing = session.vault.entries.any { it.id == entry.id }
        val normalized = entry.copy(
            title = entry.title.trim(),
            username = entry.username.trim(),
            updatedAt = now,
            createdAt = if (existing) entry.createdAt else now,
        )
        if (normalized.title.isBlank()) return message("平台名称不能为空")
        val entries = if (existing) {
            session.vault.entries.map { if (it.id == normalized.id) normalized else it }
        } else {
            session.vault.entries + normalized
        }
        saveVault(session.vault.copy(entries = entries), onSaved)
    }

    fun archiveEntry(id: String) = updateEntry(id) { it.copy(archived = true) }
    fun restoreEntry(id: String) = updateEntry(id) { it.copy(archived = false) }

    fun deleteEntryPermanently(id: String) {
        val session = unlocked ?: return
        saveVault(session.vault.copy(entries = session.vault.entries.filterNot { it.id == id }))
    }

    fun changeMasterPassword(
        oldPassword: String,
        newPassword: String,
        confirmation: String,
        onSuccess: () -> Unit,
    ) {
        val session = unlocked ?: return
        if (!validateMasterPassword(newPassword, confirmation)) return
        launchBusy {
            if (!repository.verifyMasterPassword(oldPassword)) {
                message("当前主密码不正确")
                return@launchBusy
            }
            applySaveResult(repository.changeMasterPassword(session.vault, newPassword))
            repository.disableBiometrics()
            _uiState.update { it.copy(biometricAvailable = false) }
            message("主密码已修改，请重新开启指纹解锁")
            onSuccess()
        }
    }

    fun changeAccountPassword(
        oldPassword: String,
        newPassword: String,
        confirmation: String,
        onSuccess: () -> Unit,
    ) {
        if (!validateAccountPassword(newPassword, confirmation)) return
        launchBusy {
            repository.changeAccountPassword(oldPassword, newPassword, confirmation)
            clearUnlocked()
            _uiState.update { it.copy(gate = AppGate.Login, busy = false) }
            message("账号密码已修改，请重新登录")
            onSuccess()
        }
    }

    fun retrySync() {
        launchBusy(updateGlobalBusy = false) {
            _uiState.update { it.copy(syncStatus = SyncStatus.Syncing) }
            applySyncResult(repository.retrySync(), keepMain = true)
            if (_uiState.value.syncStatus == SyncStatus.Synced) message("同步完成")
        }
    }

    fun resolveConflictKeepLocal() {
        launchBusy {
            applySyncResult(repository.forceUploadLocal(), keepMain = true)
            _uiState.update { it.copy(conflictVersion = null) }
            message("已用本地密码库覆盖云端")
        }
    }

    fun resolveConflictUseCloud() {
        launchBusy {
            repository.pullRemote()
            clearUnlocked()
            _uiState.update {
                it.copy(
                    gate = AppGate.Locked,
                    entries = emptyList(),
                    conflictVersion = null,
                    syncStatus = SyncStatus.Synced,
                    biometricAvailable = false,
                )
            }
            message("已拉取云端密码库，请重新解锁")
        }
    }

    fun updateServerUrl(url: String) {
        val parsed = runCatching { url.trim().toUri() }.getOrNull()
        if (parsed == null || parsed.scheme !in setOf("http", "https") || parsed.host.isNullOrBlank()) {
            return message("服务器地址必须以 http:// 或 https:// 开头")
        }
        if (parsed.scheme == "http" && (parsed.host != "8.152.223.204" || parsed.port != 8080)) {
            return message("自定义服务器请使用 HTTPS")
        }
        repository.updateServerUrl(url)
        _uiState.update { it.copy(serverUrl = repository.store.serverUrl) }
        message("服务器地址已保存")
    }

    fun logout() {
        viewModelScope.launch {
            repository.logout()
            clearUnlocked()
            _uiState.update { it.copy(gate = AppGate.Login, entries = emptyList()) }
        }
    }

    fun lock() {
        if (_uiState.value.gate == AppGate.Main) {
            clearUnlocked()
            _uiState.update { it.copy(gate = AppGate.Locked, entries = emptyList()) }
        }
    }

    fun showMessage(text: String) = message(text)

    fun entry(id: String): VaultEntry? = unlocked?.vault?.entries?.firstOrNull { it.id == id }

    override fun onCleared() {
        clearUnlocked()
    }

    private fun prepareExistingSession() {
        launchBusy {
            applySyncResult(repository.prepareVault())
        }
    }

    private fun updateEntry(id: String, update: (VaultEntry) -> VaultEntry) {
        val session = unlocked ?: return
        val now = Instant.now().toString()
        val entries = session.vault.entries.map {
            if (it.id == id) update(it).copy(updatedAt = now) else it
        }
        saveVault(session.vault.copy(entries = entries))
    }

    private fun saveVault(vault: Vault, onSaved: () -> Unit = {}) {
        val session = unlocked ?: return
        launchBusy(updateGlobalBusy = false) {
            applySaveResult(repository.saveVault(vault, session.key, session))
            onSaved()
        }
    }

    private fun applySaveResult(result: SaveResult) {
        when (result) {
            is SaveResult.Saved -> {
                setUnlocked(result.session)
                _uiState.update { it.copy(syncStatus = SyncStatus.Synced) }
            }
            is SaveResult.SavedOffline -> {
                setUnlocked(result.session)
                _uiState.update { it.copy(syncStatus = SyncStatus.Pending) }
                message("已保存到本地，将在联网后同步")
            }
            is SaveResult.Conflict -> {
                setUnlocked(result.session)
                _uiState.update {
                    it.copy(
                        syncStatus = SyncStatus.Conflict,
                        conflictVersion = result.currentVersion,
                    )
                }
            }
        }
    }

    private fun applySyncResult(result: SyncResult, keepMain: Boolean = false) {
        when (result) {
            SyncResult.Ready -> _uiState.update {
                it.copy(
                    gate = if (keepMain && unlocked != null) AppGate.Main else AppGate.Locked,
                    syncStatus = SyncStatus.Synced,
                )
            }
            SyncResult.NeedsSetup -> _uiState.update { it.copy(gate = AppGate.Setup) }
            SyncResult.Offline -> _uiState.update {
                it.copy(
                    gate = if (repository.store.hasVault) AppGate.Locked else AppGate.Setup,
                    syncStatus = SyncStatus.Pending,
                )
            }
            is SyncResult.Conflict -> _uiState.update {
                it.copy(
                    gate = if (keepMain && unlocked != null) AppGate.Main else AppGate.Locked,
                    syncStatus = SyncStatus.Conflict,
                    conflictVersion = result.currentVersion,
                )
            }
        }
    }

    private fun setUnlocked(session: UnlockedVault) {
        unlocked?.key?.fill(0)
        unlocked = session
        _uiState.update {
            it.copy(
                gate = AppGate.Main,
                entries = session.vault.entries,
                busy = false,
            )
        }
    }

    private fun clearUnlocked() {
        unlocked?.key?.fill(0)
        unlocked = null
    }

    private fun validateCredentials(username: String, password: String): Boolean {
        if (username.trim().isBlank()) {
            message("请输入用户名")
            return false
        }
        return validateAccountPassword(password, password)
    }

    private fun validateAccountPassword(password: String, confirmation: String): Boolean {
        if (password.length < 8) {
            message("账号密码至少需要 8 位")
            return false
        }
        if (password != confirmation) {
            message("两次输入的账号密码不一致")
            return false
        }
        return true
    }

    private fun validateMasterPassword(password: String, confirmation: String): Boolean {
        if (password.length < 10) {
            message("主密码至少需要 10 位")
            return false
        }
        if (password != confirmation) {
            message("两次输入的主密码不一致")
            return false
        }
        return true
    }

    private fun launchBusy(updateGlobalBusy: Boolean = true, block: suspend () -> Unit) {
        if (updateGlobalBusy && _uiState.value.busy) return
        viewModelScope.launch {
            if (updateGlobalBusy) _uiState.update { it.copy(busy = true) }
            try {
                block()
            } catch (_: AuthenticationExpiredException) {
                clearUnlocked()
                _uiState.update { it.copy(gate = AppGate.Login, entries = emptyList()) }
                message("登录状态已失效，请重新登录")
            } catch (error: Exception) {
                val text = when (error) {
                    is ApiException -> error.message
                    else -> error.message ?: "操作失败，请稍后重试"
                }
                message(text)
            } finally {
                if (updateGlobalBusy) _uiState.update { it.copy(busy = false) }
            }
        }
    }

    private fun message(text: String) {
        _events.tryEmit(AppEvent.Message(text))
    }

    class Factory(private val repository: VaultRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AppViewModel(repository) as T
    }
}
