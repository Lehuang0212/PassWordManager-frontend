package com.lehuang.frontend.data.store

import android.content.Context
import android.util.AtomicFile
import androidx.core.content.edit
import java.io.File
import java.util.Base64

class LocalVaultStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val vaultFile = AtomicFile(File(appContext.filesDir, VAULT_FILE_NAME))

    var token: String?
        get() = preferences.getString(KEY_TOKEN, null)
        set(value) = preferences.edit {
            if (value == null) remove(KEY_TOKEN) else putString(KEY_TOKEN, value)
        }

    var username: String
        get() = preferences.getString(KEY_USERNAME, "").orEmpty()
        set(value) = preferences.edit { putString(KEY_USERNAME, value) }

    var serverUrl: String
        get() = preferences.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
        set(value) = preferences.edit { putString(KEY_SERVER_URL, normalizeServerUrl(value)) }

    var baseVersion: Int
        get() = preferences.getInt(KEY_BASE_VERSION, 0)
        set(value) = preferences.edit { putInt(KEY_BASE_VERSION, value) }

    var dirty: Boolean
        get() = preferences.getBoolean(KEY_DIRTY, false)
        set(value) = preferences.edit { putBoolean(KEY_DIRTY, value) }

    val hasVault: Boolean get() = vaultFile.baseFile.exists()

    @Synchronized
    fun readVault(): ByteArray? = if (hasVault) vaultFile.readFully() else null

    @Synchronized
    fun writeVault(bytes: ByteArray) {
        val stream = vaultFile.startWrite()
        try {
            stream.write(bytes)
            vaultFile.finishWrite(stream)
        } catch (error: Exception) {
            vaultFile.failWrite(stream)
            throw error
        }
    }

    fun saveBiometricMaterial(wrappedKey: ByteArray, iv: ByteArray) {
        preferences.edit {
            putBoolean(KEY_BIOMETRIC_ENABLED, true)
            putString(KEY_WRAPPED_KEY, wrappedKey.toBase64())
            putString(KEY_WRAPPED_KEY_IV, iv.toBase64())
        }
    }

    fun biometricMaterial(): BiometricMaterial? {
        if (!preferences.getBoolean(KEY_BIOMETRIC_ENABLED, false)) return null
        val wrapped = preferences.getString(KEY_WRAPPED_KEY, null) ?: return null
        val iv = preferences.getString(KEY_WRAPPED_KEY_IV, null) ?: return null
        return runCatching {
            BiometricMaterial(Base64.getDecoder().decode(wrapped), Base64.getDecoder().decode(iv))
        }.getOrNull()
    }

    fun clearBiometricMaterial() {
        preferences.edit {
            remove(KEY_BIOMETRIC_ENABLED)
            remove(KEY_WRAPPED_KEY)
            remove(KEY_WRAPPED_KEY_IV)
        }
    }

    fun clearSession() {
        token = null
    }

    fun resetForDifferentUser(newUsername: String) {
        if (username.isNotBlank() && username != newUsername) {
            vaultFile.delete()
            baseVersion = 0
            dirty = false
            clearBiometricMaterial()
        }
        username = newUsername
    }

    private fun normalizeServerUrl(value: String): String =
        value.trim().trimEnd('/').ifBlank { DEFAULT_SERVER_URL }

    private fun ByteArray.toBase64(): String = Base64.getEncoder().encodeToString(this)

    data class BiometricMaterial(val wrappedKey: ByteArray, val iv: ByteArray)

    companion object {
        const val DEFAULT_SERVER_URL = "http://8.152.223.204:8080"
        private const val PREFERENCES_NAME = "password_manager_preferences"
        private const val VAULT_FILE_NAME = "vault.bin"
        private const val KEY_TOKEN = "token"
        private const val KEY_USERNAME = "username"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_BASE_VERSION = "base_version"
        private const val KEY_DIRTY = "dirty"
        private const val KEY_BIOMETRIC_ENABLED = "biometric_enabled"
        private const val KEY_WRAPPED_KEY = "wrapped_key"
        private const val KEY_WRAPPED_KEY_IV = "wrapped_key_iv"
    }
}
