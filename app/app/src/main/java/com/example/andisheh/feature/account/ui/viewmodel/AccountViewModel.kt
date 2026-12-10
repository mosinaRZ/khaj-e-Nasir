package com.example.andisheh.feature.account.ui.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.andisheh.app.di.AppContainer
import com.example.andisheh.app.di.StudentScopedViewModel
import com.example.andisheh.core.common.Outcome
import com.example.andisheh.core.model.roleLabel
import com.example.andisheh.feature.account.ui.state.AccountState
import com.example.andisheh.feature.account.ui.state.ProfileData
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** حساب: پروفایل (فقط‌خواندنی)، دستگاه‌ها، تغییر گذرواژه و خروج */
internal class AccountViewModel(container: AppContainer) : StudentScopedViewModel(container) {

    val state: StateFlow<AccountState> = forStudent { ctx ->
        combine(
            container.auth.observeDevices(ctx.actorId),
            container.account.session,
        ) { devices, session ->
            val u = container.school.user(ctx.actorId)
            val options = container.account.optionsFor(ctx.actorId)
            AccountState(
                isLoading = false,
                profile = ProfileData(
                    name = u?.name ?: ctx.actorName,
                    roles = u?.roles?.joinToString("، ") { roleLabel(it) } ?: "",
                    phone = u?.phone ?: session?.phone.orEmpty(),
                    nationalId = u?.nationalId.orEmpty(),
                    birthdate = u?.birthdate.orEmpty(),
                    status = u?.status?.label.orEmpty(),
                    children = options.filter { !it.isSelf }.map { it.name },
                ),
                studentName = ctx.studentName,
                viaParent = ctx.viaParent,
                canSwitch = options.size > 1,
                readOnly = ctx.readOnly,
                devices = devices,
                options = options,
            )
        }
    }.asState(AccountState())

    fun switchChild() = container.account.requestSwitch()

    fun logout() = container.auth.signOut()

    fun revoke(deviceId: String, onResult: (String) -> Unit) {
        val ctx = currentContext ?: return
        if (ctx.readOnly) return onResult("حالت فقط‌خواندنی")
        viewModelScope.launch {
            when (val r = container.auth.revokeDevice(ctx.actorId, deviceId)) {
                is Outcome.Ok -> onResult("دستگاه از حساب خارج شد")
                is Outcome.Fail -> onResult(r.message)
            }
        }
    }

    fun revokeOthers(onResult: (String) -> Unit) {
        val ctx = currentContext ?: return
        if (ctx.readOnly) return onResult("حالت فقط‌خواندنی")
        viewModelScope.launch {
            when (val r = container.auth.revokeOtherDevices(ctx.actorId)) {
                is Outcome.Ok -> onResult(if (r.value == 0) "دستگاه دیگری وجود ندارد" else "از ${r.value} دستگاه دیگر خارج شدید")
                is Outcome.Fail -> onResult(r.message)
            }
        }
    }

    fun changePassword(old: String, new: String, confirm: String, onResult: (error: String?) -> Unit) {
        val ctx = currentContext ?: return
        if (ctx.readOnly) return onResult("حالت فقط‌خواندنی")
        if (new != confirm) return onResult("تکرار گذرواژه با گذرواژه یکی نیست")
        viewModelScope.launch {
            when (val r = container.auth.changePassword(ctx.actorId, old, new)) {
                is Outcome.Ok -> onResult(null)
                is Outcome.Fail -> onResult(r.message)
            }
        }
    }
}
