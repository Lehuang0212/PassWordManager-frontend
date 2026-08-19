package com.lehuang.frontend.data.repo

import com.lehuang.frontend.data.crypto.BiometricKeyStore
import com.lehuang.frontend.data.crypto.VaultCrypto
import com.lehuang.frontend.data.net.ApiError
import com.lehuang.frontend.data.net.ApiProvider
import com.lehuang.frontend.data.net.ChangeAccountPasswordRequest
import com.lehuang.frontend.data.net.CredentialsRequest
import com.lehuang.frontend.data.net.PutVaultRequest
import com.lehuang.frontend.data.net.VaultResponse
import com.lehuang.frontend.data.store.LocalVaultStore
import com.lehuang.frontend.model.UnlockedVault
import com.lehuang.frontend.model.Vault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import retrofit2.Response
import java.io.IOException
import java.util.Base64

class ApiException(val statusCode: Int, override val message: String) : Exception(message)
class AuthenticationExpiredException : Exception("登录状态已失效")
class UnsyncedAccountSwitchException : Exception("当前账号有未同步修改，请先同步后再切换账号")

sealed interface SyncResult {
    data object Ready : SyncResult
    data object NeedsSetup : SyncResult
    data object Offline : SyncResult
    data class Conflict(val currentVersion: Int) : SyncResult
}

sealed interface SaveResult {
    data class Saved(val session: UnlockedVault) : SaveResult
    data class SavedOffline(val session: UnlockedVault) : SaveResult
    data class Conflict(val session: UnlockedVault, val currentVersion: Int) : SaveResult
}

class VaultRepository(
    val store: LocalVaultStore,
    val biometricKeyStore: BiometricKeyStore,
    private val apiProvider: ApiProvider,
    private val crypto: VaultCrypto,
    private val json: Json,
) {
    suspend fun register(username: String, password: String) = withContext(Dispatchers.IO) {
        val response = apiProvider.api().register(CredentialsRequest(username.trim(), password))
        if (!response.isSuccessful) throw response.toApiException()
    }

    suspend fun login(username: String, password: String): SyncResult = withContext(Dispatchers.IO) {
        val normalizedUsername = username.trim()
        if (
            store.username.isNotBlank() &&
            store.username != normalizedUsername &&
            store.dirty
        ) {
            throw UnsyncedAccountSwitchException()
        }
        val response = apiProvider.api().login(CredentialsRequest(normalizedUsername, password))
        if (!response.isSuccessful) throw response.toApiException()
        val token = response.body()?.token ?: throw ApiException(500, "登录响应缺少 token")
        store.resetForDifferentUser(normalizedUsername)
        store.token = token
        prepareVault()
    }

    suspend fun prepareVault(): SyncResult = withContext(Dispatchers.IO) {
        if (store.dirty && store.hasVault) return@withContext uploadLocal()
        try {
            val response = apiProvider.api().getVault()
            when {
                response.isSuccessful -> {
                    val remote = response.body() ?: throw ApiException(500, "云端密码库响应为空")
                    if (!store.hasVault || remote.version != store.baseVersion) {
                        store.writeVault(remote.decodeBlob())
                        store.baseVersion = remote.version
                        store.dirty = false
                        store.clearBiometricMaterial()
                        biometricKeyStore.deleteKey()
                    }
                    SyncResult.Ready
                }
                response.code() == 404 -> {
                    if (store.hasVault) uploadLocal(baseVersion = 0) else SyncResult.NeedsSetup
                }
                response.code() == 401 -> throw expired()
                else -> throw response.toApiException()
            }
        } catch (_: IOException) {
            if (store.hasVault) SyncResult.Offline else SyncResult.NeedsSetup
        }
    }

    suspend fun setupMasterPassword(password: String): SaveResult = withContext(Dispatchers.IO) {
        val session = crypto.create(password)
        persistAndUpload(session)
    }

    suspend fun unlock(password: String): UnlockedVault = withContext(Dispatchers.IO) {
        val bytes = store.readVault() ?: error("本地密码库不存在")
        crypto.unlock(password, bytes)
    }

    suspend fun unlockWithKey(key: ByteArray): UnlockedVault = withContext(Dispatchers.IO) {
        val bytes = store.readVault() ?: error("本地密码库不存在")
        crypto.unlockWithKey(key, bytes)
    }

    suspend fun verifyMasterPassword(password: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            unlock(password).key.fill(0)
        }.isSuccess
    }

    suspend fun saveVault(vault: Vault, key: ByteArray, current: UnlockedVault): SaveResult =
        withContext(Dispatchers.IO) {
            val envelope = crypto.encrypt(vault, key, current.envelope.kdf)
            persistAndUpload(UnlockedVault(vault, key.copyOf(), envelope))
        }

    suspend fun changeMasterPassword(vault: Vault, newPassword: String): SaveResult =
        withContext(Dispatchers.IO) {
            persistAndUpload(crypto.rekey(vault, newPassword))
        }

    suspend fun retrySync(): SyncResult = withContext(Dispatchers.IO) {
        if (store.dirty) uploadLocal() else prepareVault()
    }

    suspend fun forceUploadLocal(): SyncResult = withContext(Dispatchers.IO) {
        val remote = apiProvider.api().getVault()
        val currentVersion = when {
            remote.isSuccessful -> remote.body()?.version ?: 0
            remote.code() == 404 -> 0
            remote.code() == 401 -> throw expired()
            else -> throw remote.toApiException()
        }
        uploadLocal(currentVersion)
    }

    suspend fun pullRemote(): SyncResult = withContext(Dispatchers.IO) {
        val response = apiProvider.api().getVault()
        when {
            response.isSuccessful -> {
                val remote = response.body() ?: throw ApiException(500, "云端密码库响应为空")
                store.writeVault(remote.decodeBlob())
                store.baseVersion = remote.version
                store.dirty = false
                store.clearBiometricMaterial()
                biometricKeyStore.deleteKey()
                SyncResult.Ready
            }
            response.code() == 401 -> throw expired()
            else -> throw response.toApiException()
        }
    }

    suspend fun changeAccountPassword(old: String, new: String, confirm: String) =
        withContext(Dispatchers.IO) {
            val response = apiProvider.api().changeAccountPassword(
                ChangeAccountPasswordRequest(old, new, confirm),
            )
            if (!response.isSuccessful) {
                if (response.code() == 401) throw ApiException(401, "旧账号密码不正确")
                throw response.toApiException()
            }
            store.clearSession()
        }

    suspend fun logout() = withContext(Dispatchers.IO) {
        runCatching { apiProvider.api().logout() }
        store.clearSession()
    }

    fun updateServerUrl(url: String) {
        store.serverUrl = url
        apiProvider.invalidate()
    }

    fun disableBiometrics() {
        store.clearBiometricMaterial()
        biometricKeyStore.deleteKey()
    }

    private suspend fun persistAndUpload(session: UnlockedVault): SaveResult {
        store.writeVault(crypto.encodeEnvelope(session.envelope))
        store.dirty = true
        return try {
            when (val result = uploadLocal()) {
                SyncResult.Ready -> SaveResult.Saved(session)
                SyncResult.Offline -> SaveResult.SavedOffline(session)
                is SyncResult.Conflict -> SaveResult.Conflict(session, result.currentVersion)
                SyncResult.NeedsSetup -> SaveResult.SavedOffline(session)
            }
        } catch (error: AuthenticationExpiredException) {
            throw error
        } catch (_: IOException) {
            SaveResult.SavedOffline(session)
        }
    }

    private suspend fun uploadLocal(baseVersion: Int = store.baseVersion): SyncResult {
        val bytes = store.readVault() ?: return SyncResult.NeedsSetup
        val response = try {
            apiProvider.api().putVault(
                PutVaultRequest(
                    blob = Base64.getEncoder().encodeToString(bytes),
                    baseVersion = baseVersion,
                ),
            )
        } catch (_: IOException) {
            return SyncResult.Offline
        }
        return when {
            response.isSuccessful -> {
                store.baseVersion = response.body()?.version ?: (baseVersion + 1)
                store.dirty = false
                SyncResult.Ready
            }
            response.code() == 409 -> {
                val error = response.errorBody()?.string()?.let {
                    runCatching { json.decodeFromString<ApiError>(it) }.getOrNull()
                }
                SyncResult.Conflict(error?.currentVersion ?: baseVersion)
            }
            response.code() == 401 -> throw expired()
            else -> throw response.toApiException()
        }
    }

    private fun expired(): AuthenticationExpiredException {
        store.clearSession()
        return AuthenticationExpiredException()
    }

    private fun VaultResponse.decodeBlob(): ByteArray = try {
        Base64.getDecoder().decode(blob)
    } catch (_: IllegalArgumentException) {
        throw ApiException(500, "云端密码库 blob 不是有效 Base64")
    }

    private fun <T> Response<T>.toApiException(): ApiException {
        val parsed = errorBody()?.string()?.let {
            runCatching { json.decodeFromString<ApiError>(it) }.getOrNull()
        }
        val fallback = when (code()) {
            400 -> "请求内容无效"
            401 -> "用户名或账号密码错误"
            404, 405 -> "服务器暂未提供此功能"
            409 -> "用户名已存在或数据发生冲突"
            else -> "服务器请求失败（${code()}）"
        }
        return ApiException(code(), parsed?.error ?: fallback)
    }
}
