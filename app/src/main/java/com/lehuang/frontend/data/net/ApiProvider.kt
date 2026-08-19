package com.lehuang.frontend.data.net

import com.lehuang.frontend.BuildConfig
import com.lehuang.frontend.data.store.LocalVaultStore
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class ApiProvider(
    private val store: LocalVaultStore,
    private val json: Json,
) {
    @Volatile private var cachedUrl: String? = null
    @Volatile private var cachedApi: PasswordManagerApi? = null

    fun api(): PasswordManagerApi {
        val url = store.serverUrl.trimEnd('/') + "/"
        cachedApi?.takeIf { cachedUrl == url }?.let { return it }
        return synchronized(this) {
            cachedApi?.takeIf { cachedUrl == url } ?: createApi(url).also {
                cachedUrl = url
                cachedApi = it
            }
        }
    }

    fun invalidate() {
        cachedUrl = null
        cachedApi = null
    }

    private fun createApi(baseUrl: String): PasswordManagerApi {
        val client = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder().apply {
                    store.token?.takeIf(String::isNotBlank)?.let {
                        header("Authorization", "Bearer $it")
                    }
                }.build()
                chain.proceed(request)
            }
            .apply {
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.BASIC
                        },
                    )
                }
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(PasswordManagerApi::class.java)
    }
}
