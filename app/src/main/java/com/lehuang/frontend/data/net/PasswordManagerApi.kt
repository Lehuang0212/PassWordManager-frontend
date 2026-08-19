package com.lehuang.frontend.data.net

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT

interface PasswordManagerApi {
    @POST("api/register")
    suspend fun register(@Body request: CredentialsRequest): Response<StatusResponse>

    @POST("api/login")
    suspend fun login(@Body request: CredentialsRequest): Response<LoginResponse>

    @GET("api/vault")
    suspend fun getVault(): Response<VaultResponse>

    @PUT("api/vault")
    suspend fun putVault(@Body request: PutVaultRequest): Response<PutVaultResponse>

    @PUT("api/account/password")
    suspend fun changeAccountPassword(
        @Body request: ChangeAccountPasswordRequest,
    ): Response<StatusResponse>

    @POST("api/logout")
    suspend fun logout(): Response<StatusResponse>
}
