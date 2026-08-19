package com.lehuang.frontend.data.crypto

import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import com.lehuang.frontend.model.CipherEnvelope
import com.lehuang.frontend.model.KdfEnvelope
import com.lehuang.frontend.model.UnlockedVault
import com.lehuang.frontend.model.Vault
import com.lehuang.frontend.model.VaultEnvelope
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class InvalidMasterPasswordException : Exception("主密码错误")
class UnsupportedVaultException(message: String) : Exception(message)

class VaultCrypto(
    private val json: Json,
    private val secureRandom: SecureRandom = SecureRandom(),
) {
    fun create(password: String, vault: Vault = Vault()): UnlockedVault {
        val salt = randomBytes(SALT_BYTES)
        val kdf = KdfEnvelope(salt = salt.toBase64())
        val key = deriveKey(password, kdf)
        return UnlockedVault(vault, key, encrypt(vault, key, kdf))
    }

    fun unlock(password: String, envelopeBytes: ByteArray): UnlockedVault {
        val envelope = decodeEnvelope(envelopeBytes)
        val key = deriveKey(password, envelope.kdf)
        return try {
            UnlockedVault(decrypt(envelope, key), key, envelope)
        } catch (error: AEADBadTagException) {
            key.fill(0)
            throw InvalidMasterPasswordException()
        } catch (error: Exception) {
            key.fill(0)
            throw error
        }
    }

    fun unlockWithKey(key: ByteArray, envelopeBytes: ByteArray): UnlockedVault {
        val envelope = decodeEnvelope(envelopeBytes)
        return try {
            UnlockedVault(decrypt(envelope, key), key.copyOf(), envelope)
        } catch (error: AEADBadTagException) {
            throw InvalidMasterPasswordException()
        }
    }

    fun encrypt(vault: Vault, key: ByteArray, kdf: KdfEnvelope): VaultEnvelope {
        validateKdf(kdf)
        require(key.size == KEY_BYTES) { "Vault key must contain 32 bytes" }
        val nonce = randomBytes(NONCE_BYTES)
        val plaintext = json.encodeToString(vault).toByteArray(Charsets.UTF_8)
        return try {
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, nonce),
            )
            VaultEnvelope(
                kdf = kdf,
                cipher = CipherEnvelope(
                    nonce = nonce.toBase64(),
                    ciphertext = cipher.doFinal(plaintext).toBase64(),
                ),
            )
        } finally {
            plaintext.fill(0)
        }
    }

    fun rekey(vault: Vault, newPassword: String): UnlockedVault = create(newPassword, vault)

    fun encodeEnvelope(envelope: VaultEnvelope): ByteArray =
        json.encodeToString(envelope).toByteArray(Charsets.UTF_8)

    fun decodeEnvelope(bytes: ByteArray): VaultEnvelope {
        val envelope = json.decodeFromString<VaultEnvelope>(bytes.toString(Charsets.UTF_8))
        if (envelope.version != ENVELOPE_VERSION) {
            throw UnsupportedVaultException("不支持的密码库版本：${envelope.version}")
        }
        validateKdf(envelope.kdf)
        if (envelope.cipher.algorithm != "aes-256-gcm") {
            throw UnsupportedVaultException("不支持的加密算法")
        }
        if (envelope.cipher.nonce.fromBase64().size != NONCE_BYTES) {
            throw UnsupportedVaultException("密码库 nonce 格式无效")
        }
        return envelope
    }

    private fun deriveKey(password: String, kdf: KdfEnvelope): ByteArray {
        validateKdf(kdf)
        val passwordBytes = password.toByteArray(Charsets.UTF_8)
        val salt = kdf.salt.fromBase64()
        return try {
            val result = Argon2Kt().hash(
                mode = Argon2Mode.ARGON2_ID,
                password = passwordBytes,
                salt = salt,
                tCostInIterations = kdf.time,
                mCostInKibibyte = kdf.memory,
                parallelism = kdf.parallelism,
                hashLengthInBytes = kdf.keyLength,
            )
            try {
                result.rawHashAsByteArray()
            } finally {
                result.rawHash.wipe()
                result.encodedOutput.wipe()
            }
        } finally {
            passwordBytes.fill(0)
            salt.fill(0)
        }
    }

    private fun decrypt(envelope: VaultEnvelope, key: ByteArray): Vault {
        val nonce = envelope.cipher.nonce.fromBase64()
        val ciphertext = envelope.cipher.ciphertext.fromBase64()
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, nonce),
        )
        val plaintext = cipher.doFinal(ciphertext)
        return try {
            json.decodeFromString<Vault>(plaintext.toString(Charsets.UTF_8))
        } finally {
            plaintext.fill(0)
            nonce.fill(0)
            ciphertext.fill(0)
        }
    }

    private fun validateKdf(kdf: KdfEnvelope) {
        if (
            kdf.algorithm != "argon2id" ||
            kdf.time != KDF_TIME ||
            kdf.memory != KDF_MEMORY_KIB ||
            kdf.parallelism != KDF_PARALLELISM ||
            kdf.keyLength != KEY_BYTES ||
            kdf.salt.fromBase64().size != SALT_BYTES
        ) {
            throw UnsupportedVaultException("密码库 KDF 参数无效或不受支持")
        }
    }

    private fun randomBytes(size: Int) = ByteArray(size).also(secureRandom::nextBytes)

    private fun java.nio.ByteBuffer.wipe() {
        clear()
        while (hasRemaining()) put(0)
        clear()
    }

    private fun ByteArray.toBase64(): String = Base64.getEncoder().encodeToString(this)
    private fun String.fromBase64(): ByteArray = try {
        Base64.getDecoder().decode(this)
    } catch (error: IllegalArgumentException) {
        throw UnsupportedVaultException("密码库 Base64 数据无效")
    }

    companion object {
        const val KDF_TIME = 3
        const val KDF_MEMORY_KIB = 65_536
        const val KDF_PARALLELISM = 4
        const val KEY_BYTES = 32
        const val SALT_BYTES = 16
        const val NONCE_BYTES = 12
        const val GCM_TAG_BITS = 128
        const val ENVELOPE_VERSION = 1
        const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
