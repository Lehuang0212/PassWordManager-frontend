package com.lehuang.frontend.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.Instant
import java.util.UUID

@Serializable
data class Vault(
    val version: Int = 1,
    val entries: List<VaultEntry> = emptyList(),
)

@Serializable
data class VaultEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val username: String,
    val password: String,
    @SerialName("verify_phone") val verifyPhone: String = "",
    @SerialName("verify_email") val verifyEmail: String = "",
    val notes: String = "",
    val category: String = "",
    val archived: Boolean = false,
    @SerialName("created_at") val createdAt: String = Instant.now().toString(),
    @SerialName("updated_at") val updatedAt: String = Instant.now().toString(),
)

@Serializable
data class VaultEnvelope(
    val version: Int = 1,
    val kdf: KdfEnvelope,
    val cipher: CipherEnvelope,
)

@Serializable
data class KdfEnvelope(
    val algorithm: String = "argon2id",
    val salt: String,
    val time: Int = 3,
    val memory: Int = 65_536,
    val parallelism: Int = 4,
    @SerialName("key_len") val keyLength: Int = 32,
)

@Serializable
data class CipherEnvelope(
    val algorithm: String = "aes-256-gcm",
    val nonce: String,
    val ciphertext: String,
)

data class UnlockedVault(
    val vault: Vault,
    val key: ByteArray,
    val envelope: VaultEnvelope,
)
