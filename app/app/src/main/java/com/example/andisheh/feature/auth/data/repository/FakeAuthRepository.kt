package com.example.andisheh.feature.auth.data.repository

import androidx.compose.runtime.snapshotFlow
import com.example.andisheh.core.common.AppClock
import com.example.andisheh.core.common.AppConfig
import com.example.andisheh.core.common.Outcome
import com.example.andisheh.core.model.AccountStatus
import com.example.andisheh.core.model.AppUser
import com.example.andisheh.core.model.Device
import com.example.andisheh.core.model.SchoolStore
import com.example.andisheh.core.model.log
import com.example.andisheh.feature.account.data.repository.AccountSession
import com.example.andisheh.feature.account.domain.model.AppSession
import com.example.andisheh.feature.account.domain.model.SessionKind
import com.example.andisheh.feature.auth.domain.model.AuthResult
import com.example.andisheh.feature.auth.domain.model.DeviceInfo
import com.example.andisheh.feature.auth.domain.model.OtpPurpose
import com.example.andisheh.feature.auth.domain.repository.AuthRepository
import com.example.andisheh.feature.auth.domain.usecase.normalizePhone
import com.example.andisheh.feature.auth.domain.usecase.validatePassword
import com.example.andisheh.feature.security.model.ActiveSession
import com.example.andisheh.feature.security.model.LoginAttempt
import com.example.andisheh.feature.security.model.LoginResult
import com.example.andisheh.feature.security.model.SecurityStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * ورود نمایشی روی کاربران SchoolStore. رفتارهای spec:
 * - ثبت‌نام عمومی نداریم؛ فقط حساب‌های ساخته‌شده توسط رییس
 * - حساب فعال‌نشده: OTP پیامکی ← تعیین گذرواژه (§۵.۱)
 * - قفل حساب پس از ۵ ورود ناموفق (§۹)
 * - سقف ۳ دستگاه؛ دستگاه چهارم با انتخاب دستگاه قبلی + تأیید OTP (§۵.۱)
 * - هر تلاش ورود در SecurityStore ثبت می‌شود تا داشبورد امنیتی رییس ببیند (§۵.۱۱)
 */
internal class FakeAuthRepository(
    private val school: SchoolStore,
    private val security: SecurityStore,
    private val account: AccountSession,
    private val clock: AppClock,
) : AuthRepository {

    private val passwords = mutableMapOf<String, String>()
    private val failures = mutableMapOf<String, Int>()
    private val consented = mutableSetOf<String>()
    private var seq = 9000

    private val thisDevice = Device("dev-this", "این دستگاه (اندروید)", "AND-LOCAL-01", "آنلاین")

    private fun userByPhone(phone: String): AppUser? =
        school.users.firstOrNull { it.hasOwnPhone && normalizePhone(it.phone) == normalizePhone(phone) }

    private fun passwordOf(userId: String) = passwords[userId] ?: "demo1234"

    private fun record(userId: String?, identity: String, result: LoginResult) {
        security.attempts.add(
            0,
            LoginAttempt("la${seq++}", userId, identity, thisDevice.name, "192.168.1.20", clock.now(), result),
        )
    }

    override suspend fun loginWithPassword(phone: String, password: String): AuthResult {
        val p = normalizePhone(phone)
        if (p == OWNER_PHONE) {
            return if (password == OWNER_PASSWORD) {
                AuthResult.SignedIn(AppSession(AppConfig.OWNER_ID, "رییس آموزشگاه", p, SessionKind.OWNER, listOf("owner")))
            } else AuthResult.Failed("شماره یا گذرواژه درست نیست")
        }
        val u = userByPhone(p)
        if (u == null) {
            record(null, p, LoginResult.UNKNOWN_USER)
            return AuthResult.Failed("شماره یا گذرواژه درست نیست")
        }
        if (u.status == AccountStatus.LOCKED) {
            record(u.id, p, LoginResult.LOCKED)
            return AuthResult.Failed("حساب شما قفل شده است؛ با آموزشگاه تماس بگیرید.")
        }
        if (u.status == AccountStatus.UNACTIVATED) return AuthResult.NeedsOtp(p, OtpPurpose.ACTIVATION)
        if (password != passwordOf(u.id)) {
            val n = (failures[u.id] ?: 0) + 1
            failures[u.id] = n
            record(u.id, p, LoginResult.WRONG_PASSWORD)
            if (n >= MAX_FAILURES) {
                school.updateUser(u.id) { it.copy(status = AccountStatus.LOCKED).log("قفل حساب به‌دلیل ${MAX_FAILURES} ورود ناموفق • هم‌اکنون") }
                return AuthResult.Failed("به‌دلیل ورودهای ناموفق، حساب قفل شد؛ با آموزشگاه تماس بگیرید.")
            }
            return AuthResult.Failed("شماره یا گذرواژه درست نیست (${MAX_FAILURES - n} تلاش باقی مانده)")
        }
        failures.remove(u.id)
        return finishLogin(u, p)
    }

    private fun finishLogin(u: AppUser, phone: String): AuthResult {
        val already = u.devices.any { it.id == thisDevice.id }
        if (!already && u.devices.size >= AppConfig.MAX_DEVICES) {
            return AuthResult.DeviceLimit(phone, u.devices.map { it.toInfo() })
        }
        return AuthResult.SignedIn(complete(u, phone))
    }

    private fun complete(u: AppUser, phone: String): AppSession {
        if (u.devices.none { it.id == thisDevice.id }) {
            school.updateUser(u.id) { it.copy(devices = it.devices + thisDevice, online = true).log("ورود موفق از این دستگاه • هم‌اکنون") }
        } else school.updateUser(u.id) { it.copy(online = true) }
        security.sessions.add(0, ActiveSession("as${seq++}", u.id, u.name, thisDevice.name, "192.168.1.20", clock.now(), clock.now(), current = false))
        record(u.id, phone, LoginResult.SUCCESS)
        val kind = if ("student" in u.roles || "parent" in u.roles) SessionKind.FAMILY else SessionKind.STAFF
        return AppSession(u.id, u.name, phone, kind, u.roles, deviceId = thisDevice.id)
    }

    override suspend fun requestOtp(phone: String, purpose: OtpPurpose): Outcome<String> {
        val p = normalizePhone(phone)
        if (p != OWNER_PHONE && userByPhone(p) == null) return Outcome.Fail("این شماره در آموزشگاه ثبت نشده است")
        return Outcome.Ok(if (AppConfig.DEMO_MODE) AppConfig.DEMO_OTP else "")
    }

    override suspend fun verifyOtp(phone: String, code: String, purpose: OtpPurpose, removeDeviceId: String?): AuthResult {
        val p = normalizePhone(phone)
        if (normalizePhone(code) != AppConfig.DEMO_OTP) return AuthResult.Failed("کد واردشده درست نیست")
        if (p == OWNER_PHONE) {
            return AuthResult.SignedIn(AppSession(AppConfig.OWNER_ID, "رییس آموزشگاه", p, SessionKind.OWNER, listOf("owner")))
        }
        val u = userByPhone(p) ?: return AuthResult.Failed("حساب پیدا نشد")
        if (u.status == AccountStatus.LOCKED) return AuthResult.Failed("حساب شما قفل شده است؛ با آموزشگاه تماس بگیرید.")
        return when (purpose) {
            OtpPurpose.ACTIVATION -> AuthResult.NeedsPassword(p)
            OtpPurpose.LOGIN -> finishLogin(u, p)
            OtpPurpose.DEVICE_SWAP -> {
                if (removeDeviceId != null) {
                    school.updateUser(u.id) { it.copy(devices = it.devices.filter { d -> d.id != removeDeviceId }).log("خروج از دستگاه با تأیید OTP • هم‌اکنون") }
                }
                finishLogin(school.user(u.id) ?: u, p)
            }
        }
    }

    override suspend fun setInitialPassword(phone: String, password: String): AuthResult {
        validatePassword(password)?.let { return AuthResult.Failed(it) }
        val u = userByPhone(phone) ?: return AuthResult.Failed("حساب پیدا نشد")
        passwords[u.id] = password
        school.updateUser(u.id) { it.copy(status = AccountStatus.ACTIVE).log("فعال‌سازی حساب و تعیین گذرواژه • هم‌اکنون") }
        return finishLogin(school.user(u.id) ?: u, normalizePhone(phone))
    }

    override fun needsConsent(userId: String): Boolean = userId != AppConfig.OWNER_ID && userId !in consented
    override fun acceptConsent(userId: String) { consented += userId }

    override suspend fun changePassword(userId: String, oldPassword: String, newPassword: String): Outcome<Unit> {
        if (oldPassword != passwordOf(userId)) return Outcome.Fail("گذرواژه‌ی فعلی درست نیست")
        validatePassword(newPassword)?.let { return Outcome.Fail(it) }
        if (newPassword == oldPassword) return Outcome.Fail("گذرواژه‌ی جدید باید با قبلی متفاوت باشد")
        passwords[userId] = newPassword
        school.updateUser(userId) { it.log("تغییر گذرواژه توسط کاربر • هم‌اکنون") }
        return Outcome.Ok(Unit)
    }

    override fun observeDevices(userId: String): Flow<List<DeviceInfo>> =
        snapshotFlow { school.user(userId)?.devices.orEmpty() }.map { list -> list.map { it.toInfo() } }

    override suspend fun revokeDevice(userId: String, deviceId: String): Outcome<Unit> {
        if (deviceId == thisDevice.id) return Outcome.Fail("برای خروج از این دستگاه از «خروج از حساب» استفاده کنید")
        school.updateUser(userId) { it.copy(devices = it.devices.filter { d -> d.id != deviceId }).log("خروج از دستگاه توسط کاربر • هم‌اکنون") }
        return Outcome.Ok(Unit)
    }

    override suspend fun revokeOtherDevices(userId: String): Outcome<Int> {
        val before = school.user(userId)?.devices.orEmpty()
        val keep = before.filter { it.id == thisDevice.id }
        school.updateUser(userId) { it.copy(devices = keep).log("خروج از همه‌ی دستگاه‌های دیگر • هم‌اکنون") }
        return Outcome.Ok(before.size - keep.size)
    }

    override fun signOut() {
        account.signOut()
    }

    private fun Device.toInfo() = DeviceInfo(id, name, lastSeen, current = id == thisDevice.id)

    private companion object {
        const val MAX_FAILURES = 5
        const val OWNER_PHONE = "09120000000"
        const val OWNER_PASSWORD = "owner1234"
    }
}
