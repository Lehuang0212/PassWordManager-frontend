package com.lehuang.frontend.data.net

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class CredentialsRequest(val username: String, val password: String)

@Serializable
data class LoginResponse(val token: String)

@Serializable
data class StatusResponse(val status: String)

@Serializable
data class VaultResponse(
    val blob: String,
    val version: Int,
    @SerialName("updated_at") val updatedAt: String = "",
)

@Serializable
data class PutVaultRequest(
    val blob: String,
    @SerialName("base_version") val baseVersion: Int,
)

@Serializable
data class PutVaultResponse(val version: Int)

@Serializable
data class ChangeAccountPasswordRequest(
    @SerialName("old_password") val oldPassword: String,
    @SerialName("new_password") val newPassword: String,
    @SerialName("confirm_password") val confirmPassword: String,
)

@Serializable
data class ApiError(
    val error: String = "请求失败",
    @SerialName("current_version") val currentVersion: Int? = null,
)
