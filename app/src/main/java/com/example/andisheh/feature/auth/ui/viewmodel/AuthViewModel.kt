package com.example.andisheh.feature.auth.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.core.common.Outcome
import com.example.andisheh.feature.auth.domain.model.AuthResult
import com.example.andisheh.feature.auth.domain.model.OtpPurpose
import com.example.andisheh.feature.auth.domain.usecase.isValidPhone
import com.example.andisheh.feature.auth.domain.usecase.normalizePhone
import com.example.andisheh.feature.auth.ui.state.AuthState
import com.example.andisheh.feature.auth.ui.state.AuthStep
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** ماشین‌حالت ورود: مشخصات ← (OTP | انتخاب دستگاه | تعیین گذرواژه) ← رضایت‌نامه ← ورود */
internal class AuthViewModel(private val container: AppContainer) : ViewModel() {
    private val auth = container.auth
    private val _state = MutableStateFlow(AuthState())
    val state: StateFlow<AuthState> = _state.asStateFlow()
    private var timer: Job? = null

    fun loginWithPassword(phone: String, password: String) {
        if (!isValidPhone(phone)) return fail("شماره‌ی همراه را به‌صورت ۰۹۱۲۳۴۵۶۷۸۹ وارد کنید")
        if (password.isBlank()) return fail("گذرواژه را وارد کنید")
        run { auth.loginWithPassword(phone, password) }
    }

    fun loginWithOtp(phone: String) {
        if (!isValidPhone(phone)) return fail("شماره‌ی همراه را به‌صورت ۰۹۱۲۳۴۵۶۷۸۹ وارد کنید")
        sendOtp(normalizePhone(phone), OtpPurpose.LOGIN)
    }

    fun resend() {
        val s = _state.value
        if (s.resendIn > 0) return
        sendOtp(s.phone, s.purpose)
    }

    fun submitOtp(code: String) {
        val s = _state.value
        if (code.length < 5) return
        run { auth.verifyOtp(s.phone, code, s.purpose, s.removeDeviceId) }
    }

    fun pickDeviceToRemove(deviceId: String) {
        val s = _state.value
        _state.update { it.copy(removeDeviceId = deviceId) }
        sendOtp(s.phone, OtpPurpose.DEVICE_SWAP)
    }

    fun setPassword(password: String, confirm: String) {
        if (password != confirm) return fail("تکرار گذرواژه با گذرواژه یکی نیست")
        run { auth.setInitialPassword(_state.value.phone, password) }
    }

    fun acceptConsent() {
        val p = _state.value.pending ?: return
        auth.acceptConsent(p.userId)
        container.account.signIn(p)
    }

    fun back() {
        timer?.cancel()
        _state.value = AuthState()
    }

    private fun sendOtp(phone: String, purpose: OtpPurpose) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            when (val r = auth.requestOtp(phone, purpose)) {
                is Outcome.Ok -> {
                    _state.update {
                        it.copy(busy = false, step = AuthStep.OTP, phone = phone, purpose = purpose, demoHint = r.value.ifBlank { null })
                    }
                    startTimer()
                }
                is Outcome.Fail -> _state.update { it.copy(busy = false, error = r.message) }
            }
        }
    }

    private fun run(block: suspend () -> AuthResult) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null) }
            handle(block())
        }
    }

    private fun handle(r: AuthResult) {
        when (r) {
            is AuthResult.Failed -> _state.update { it.copy(busy = false, error = r.message) }
            is AuthResult.NeedsOtp -> sendOtp(r.phone, r.purpose)
            is AuthResult.DeviceLimit -> _state.update {
                it.copy(busy = false, step = AuthStep.DEVICE_LIMIT, phone = r.phone, devices = r.devices, error = null)
            }
            is AuthResult.NeedsPassword -> _state.update { it.copy(busy = false, step = AuthStep.SET_PASSWORD, phone = r.phone, error = null) }
            is AuthResult.SignedIn -> {
                if (auth.needsConsent(r.session.userId)) {
                    _state.update { it.copy(busy = false, step = AuthStep.CONSENT, pending = r.session, error = null) }
                } else {
                    _state.update { it.copy(busy = false) }
                    container.account.signIn(r.session)
                }
            }
        }
    }

    private fun fail(msg: String) = _state.update { it.copy(error = msg) }

    private fun startTimer() {
        timer?.cancel()
        timer = viewModelScope.launch {
            for (left in 60 downTo 0) {
                _state.update { it.copy(resendIn = left) }
                delay(1_000)
            }
        }
    }
}
