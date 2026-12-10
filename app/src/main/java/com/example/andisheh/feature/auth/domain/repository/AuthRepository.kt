package com.example.andisheh.feature.auth.domain.repository

import com.example.andisheh.core.common.Outcome
import com.example.andisheh.feature.auth.domain.model.AuthResult
import com.example.andisheh.feature.auth.domain.model.DeviceInfo
import com.example.andisheh.feature.auth.domain.model.OtpPurpose
import kotlinx.coroutines.flow.Flow

internal interface AuthRepository {
    suspend fun loginWithPassword(phone: String, password: String): AuthResult
    /** مقدار موفق = راهنمای نمایشی کد (در نسخه‌ی واقعی خالی؛ کد با پیامک می‌رود) */
    suspend fun requestOtp(phone: String, purpose: OtpPurpose): Outcome<String>
    suspend fun verifyOtp(phone: String, code: String, purpose: OtpPurpose, removeDeviceId: String?): AuthResult
    suspend fun setInitialPassword(phone: String, password: String): AuthResult

    fun needsConsent(userId: String): Boolean
    fun acceptConsent(userId: String)

    /** تغییر گذرواژه تنها چیزی است که کاربر خودش می‌تواند تغییر دهد (spec §۳.۱) */
    suspend fun changePassword(userId: String, oldPassword: String, newPassword: String): Outcome<Unit>
    fun observeDevices(userId: String): Flow<List<DeviceInfo>>
    suspend fun revokeDevice(userId: String, deviceId: String): Outcome<Unit>
    suspend fun revokeOtherDevices(userId: String): Outcome<Int>
    fun signOut()
}
