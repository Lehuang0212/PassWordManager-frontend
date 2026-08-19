package com.lehuang.frontend

import com.lehuang.frontend.data.crypto.VaultCrypto
import com.lehuang.frontend.model.KdfEnvelope
import com.lehuang.frontend.model.Vault
import com.lehuang.frontend.model.VaultEntry
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class VaultCryptoTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
    private val crypto = VaultCrypto(json)
    private val key = ByteArray(32) { it.toByte() }
    private val kdf = KdfEnvelope(
        salt = Base64.getEncoder().encodeToString(ByteArray(16) { (it + 1).toByte() }),
    )

    @Test
    fun envelopeRoundTripWithKnownKey() {
        val vault = Vault(
            entries = listOf(
                VaultEntry(
                    title = "GitHub",
                    username = "alice@example.com",
                    password = "correct horse battery staple",
                    verifyEmail = "alice@example.com",
                    category = "开发",
                ),
            ),
        )

        val envelope = crypto.encrypt(vault, key, kdf)
        val unlocked = crypto.unlockWithKey(key, crypto.encodeEnvelope(envelope))

        assertEquals(vault, unlocked.vault)
        assertEquals("argon2id", envelope.kdf.algorithm)
        assertEquals(3, envelope.kdf.time)
        assertEquals(65_536, envelope.kdf.memory)
        assertEquals(4, envelope.kdf.parallelism)
        assertEquals(32, envelope.kdf.keyLength)
        assertEquals(12, Base64.getDecoder().decode(envelope.cipher.nonce).size)
        assertTrue(Base64.getDecoder().decode(envelope.cipher.ciphertext).size > 16)
        unlocked.key.fill(0)
    }

    @Test
    fun encryptionNeverReusesNonce() {
        val vault = Vault(entries = listOf(VaultEntry(title = "A", username = "u", password = "p")))

        val first = crypto.encrypt(vault, key, kdf)
        val second = crypto.encrypt(vault, key, kdf)

        assertNotEquals(first.cipher.nonce, second.cipher.nonce)
        assertNotEquals(first.cipher.ciphertext, second.cipher.ciphertext)
    }

    @Test
    fun plaintextModelUsesContractFieldNamesAndIgnoresUnknownFields() {
        val raw = """
            {
              "version": 1,
              "unknown_root": true,
              "entries": [{
                "id": "id-1",
                "title": "Mail",
                "username": "alice",
                "password": "secret",
                "verify_phone": "10086",
                "verify_email": "alice@example.com",
                "notes": "",
                "category": "工作",
                "archived": false,
                "created_at": "2026-08-19T00:00:00Z",
                "updated_at": "2026-08-19T00:00:00Z",
                "future_field": "ignored"
              }]
            }
        """.trimIndent()

        val vault = json.decodeFromString<Vault>(raw)
        val encoded = json.encodeToString(Vault.serializer(), vault)

        assertEquals("10086", vault.entries.single().verifyPhone)
        assertEquals("alice@example.com", vault.entries.single().verifyEmail)
        assertTrue(encoded.contains("\"verify_phone\""))
        assertTrue(encoded.contains("\"created_at\""))
        assertFalse(encoded.contains("future_field"))
    }
}
