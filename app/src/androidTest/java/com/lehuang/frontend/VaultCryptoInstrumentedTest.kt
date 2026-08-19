package com.lehuang.frontend

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lehuang.frontend.data.crypto.VaultCrypto
import com.lehuang.frontend.model.Vault
import com.lehuang.frontend.model.VaultEntry
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VaultCryptoInstrumentedTest {
    @Test
    fun argon2idAndAesGcmRoundTrip() {
        val crypto = VaultCrypto(Json { ignoreUnknownKeys = true; encodeDefaults = true })
        val password = "device-only-master-password"
        val vault = Vault(entries = listOf(VaultEntry(title = "Test", username = "alice", password = "secret")))

        val created = crypto.create(password, vault)
        val unlocked = crypto.unlock(password, crypto.encodeEnvelope(created.envelope))

        assertEquals(vault, unlocked.vault)
        assertEquals(3, created.envelope.kdf.time)
        assertEquals(65_536, created.envelope.kdf.memory)
        assertEquals(4, created.envelope.kdf.parallelism)
        assertNotEquals(created.envelope.cipher.nonce, crypto.encrypt(vault, created.key, created.envelope.kdf).cipher.nonce)
        created.key.fill(0)
        unlocked.key.fill(0)
    }
}
