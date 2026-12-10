package com.example.andisheh.feature.auth.domain.model

import com.example.andisheh.feature.account.domain.model.AppSession

internal enum class OtpPurpose { LOGIN, ACTIVATION, DEVICE_SWAP }

internal data class DeviceInfo(val id: String, val name: String, val lastSeen: String, val current: Boolean)

internal sealed interface AuthResult {
    data class SignedIn(val session: AppSession) : AuthResult
    data class NeedsOtp(val phone: String, val purpose: OtpPurpose) : AuthResult
    /** سقف ۳ دستگاه (spec §۵.۱): باید یکی برای خروج انتخاب شود */
    data class DeviceLimit(val phone: String, val devices: List<DeviceInfo>) : AuthResult
    data class NeedsPassword(val phone: String) : AuthResult
    data class Failed(val message: String) : AuthResult
}
