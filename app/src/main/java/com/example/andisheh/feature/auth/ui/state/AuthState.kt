package com.example.andisheh.feature.auth.ui.state

import com.example.andisheh.feature.account.domain.model.AppSession
import com.example.andisheh.feature.auth.domain.model.DeviceInfo
import com.example.andisheh.feature.auth.domain.model.OtpPurpose

internal enum class AuthStep { CREDENTIALS, OTP, DEVICE_LIMIT, SET_PASSWORD, CONSENT }

internal data class AuthState(
    val step: AuthStep = AuthStep.CREDENTIALS,
    val busy: Boolean = false,
    val phone: String = "",
    val purpose: OtpPurpose = OtpPurpose.LOGIN,
    val devices: List<DeviceInfo> = emptyList(),
    val removeDeviceId: String? = null,
    val error: String? = null,
    val resendIn: Int = 0,
    val demoHint: String? = null,
    val pending: AppSession? = null,
)
