package com.example.andisheh.feature.account.ui.state

import com.example.andisheh.feature.account.domain.model.ContextOption
import com.example.andisheh.feature.auth.domain.model.DeviceInfo

internal data class ProfileData(
    val name: String = "",
    val roles: String = "",
    val phone: String = "",
    val nationalId: String = "",
    val birthdate: String = "",
    val status: String = "",
    val children: List<String> = emptyList(),
)

internal data class AccountState(
    val isLoading: Boolean = true,
    val profile: ProfileData = ProfileData(),
    val studentName: String = "",
    val viaParent: Boolean = false,
    val canSwitch: Boolean = false,
    val readOnly: Boolean = false,
    val devices: List<DeviceInfo> = emptyList(),
    val options: List<ContextOption> = emptyList(),
)
