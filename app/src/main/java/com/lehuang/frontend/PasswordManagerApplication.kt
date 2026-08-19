package com.lehuang.frontend

import android.app.Application
import com.lehuang.frontend.data.crypto.BiometricKeyStore
import com.lehuang.frontend.data.crypto.VaultCrypto
import com.lehuang.frontend.data.net.ApiProvider
import com.lehuang.frontend.data.repo.VaultRepository
import com.lehuang.frontend.data.store.LocalVaultStore
import kotlinx.serialization.json.Json

class PasswordManagerApplication : Application() {
    val json: Json by lazy {
        Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            explicitNulls = false
        }
    }

    val repository: VaultRepository by lazy {
        val store = LocalVaultStore(this)
        VaultRepository(
            store = store,
            biometricKeyStore = BiometricKeyStore(),
            apiProvider = ApiProvider(store, json),
            crypto = VaultCrypto(json),
            json = json,
        )
    }
}
