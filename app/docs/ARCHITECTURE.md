# معماری کلاینت اندروید

مطابق spec §۷.۴: MVVM + Clean Architecture، Offline-First با Room، RTL و تقویم جلالی.

## تصمیم: یک ماژول Gradle امروز، مرز ماژول‌ها از همین حالا
کدهای موجود همه `internal` هستند و در یک ماژول به هم وصل‌اند؛ تقسیم فوری به چند ماژول Gradle
یعنی تغییر دادن visibility و دست‌زدن به منطق. بنابراین:
- همه‌چیز فعلاً در `:app` است.
- پکیج‌ها دقیقاً مطابق ماژول‌های آینده چیده شده‌اند (`core.*`, `feature.<x>.*`)؛ جدا کردن هر کدام بعداً
  فقط جابه‌جایی پوشه + `include(...)` در `settings.gradle.kts` است (نمونه‌اش کامنت شده).

## لایه‌ها
| لایه | پوشه | مسئولیت |
|---|---|---|
| presentation | `feature/<x>/ui` (+ `viewmodel`, `state`) | Compose + ViewModel؛ فقط به domain وابسته |
| domain | `feature/<x>/domain/{model,repository,usecase}` | منطق خالص Kotlin، اینترفیس Repository |
| data | `feature/<x>/data/{local,remote,mapper,repository}` | Room، API/DTO، Mapper، پیاده‌سازی Repository |
| core | `core/*` | پایه‌های مشترک (شبکه، دیتابیس، سینک، امنیت توکن…) |

قاعده‌ی وابستگی: `ui → domain ← data`؛ feature به feature دیگر مستقیم وابسته نمی‌شود (از طریق domain/core).

### وضعیت فعلی پوشه‌ها
- `feature/<x>/ui` = صفحه‌های موجود شما (لایه‌ی presentation).
- `feature/<x>/model` = مدل + استور درون‌حافظه‌ی نمونه (`CommsStore`, `SecurityStore`, `SettingsStore`).
  این‌ها موقتاً domain+data+state را با هم دارند؛ با اتصال بک‌اند به `domain/model`، `data/repository` و `ui/viewmodel` شکسته می‌شوند.
- `core/model/SchoolModels.kt` = هسته‌ی مشترک (کاربر، دوره، جلسه، Jalali، `SchoolStore`). بعداً بین
  `feature/users`, `feature/education`, `core/common` تقسیم می‌شود.
- `app/AppViewModel` گراف وابستگی استورها را نگه می‌دارد تا با چرخش صفحه ریست نشوند.

## آفلاین و سینک (docs/SYNC.md بک‌اند)
`core/sync/pull` (دلتا با cursor روی `/v1/sync/pull`، تراکنش Room)، `core/sync/push` + `queue` (فقط صف حضور و غیاب،
با `opId` یکتا)، و UI فقط از Room می‌خواند. مالی/کاربران/چت/نمره‌دهی = فقط آنلاین. HTTP 426 → صفحه‌ی `feature/appupdate`.

## نقش‌ها
دسترسی بر پایه‌ی **مجوز (RBAC با scope)** است، نه شرط روی نام نقش. پوشه‌های `feature/dashboard/role/{owner,manager,teacher,student,parent,class_monitor}`
فقط برای چیدمان صفحه‌ی خانه‌ی هر نقش‌اند؛ نمایش هر امکان باید از مجوز سرور/`SecurityStore` بیاید.
(والد: انتخاب فرزند در هر بار باز شدن اپ → `feature/account`.)

## تست
- `src/test`: JVM خالص (منطق جلالی، ترم، فرمت). `src/test/resources/fixtures` برای JSON نمونه‌ی پاسخ‌های بک‌اند.
- `src/androidTest`: Compose UI (نمونه: `AppSmokeTest`)، تست Room/Migration زیر `core/database`.

## تغییر نسبت به فایل‌های شما
فقط خط `package` و بلوک `import` (صریح) هر فایل عوض شده؛ بدنه‌ی هیچ فایلی دست نخورده.

---

## ادغام سه پنل در یک اپ (یک ورود، سه پنل)

یک جریان ورود (`feature/auth`: گذرواژه/OTP، حداکثر ۳ دستگاه، قفل حساب) و یک `AppViewModel` که **همه‌ی استورها** را نگه می‌دارد؛
`AppRoot` بعد از ورود بر اساس `AppSession.kind` پنل را انتخاب می‌کند:

| `SessionKind` | چه کسی | پنل | منبع صفحه‌ها |
|---|---|---|---|
| `OWNER` | رییس | `HomeShell` (۴۴ صفحه‌ی منوی مدیریت) | `FeatureCatalog`؛ گروه «مالی و حقوق» با صفحه‌های مالی/حقوق پوسته‌ی کارکنان و مجوز کامل |
| `STAFF` | مدیر، استاد، حسابدار، منشی، پشتیبان، مبصر | `StaffShell` | `StaffFeatures` + `StaffAccounts` (RBAC: نقش ← مجوز + دامنه) |
| `FAMILY` | دانشجو، والد | `UserApp` (NavHost + تب‌ها) | feature‌های `data/domain/ui` با `AppContainer` |

یک شخص چند نقش دارد (spec §۴.۱): `AccountSession.otherPanel()` اگر کاربر هم‌زمان خانواده و کارمند/مبصر باشد
دکمه‌ی «رفتن به پنل …» را در «بیشتر» (خانواده) یا «حساب» (کارکنان) نشان می‌دهد و `switchPanel()` همان نشست را به پنل دیگر می‌برد.
`DisposableEffect` در `AppRoot` ورود/خروج `AccessSession` را با عمر پنل هماهنگ می‌کند تا نام کنشگر Audit log درست باشد.

### تعارض‌هایی که در ادغام حل شد
- صفحه‌های هم‌نام کارکنان با خانواده: `Attendance/Calendar/Exams/FinanceScreen` ← `StaffAttendanceScreen` و … (فایل‌ها هم `Staff*` شدند).
- `SwAvatar` (خانواده: `accent`) و (کارکنان: `filled`) هم‌امضا بودند ← نسخه‌ی کارکنان `SwStaffAvatar` شد.
- `SwBadge` و `SwSparkline` که در `UserKit` و `SwissExtras` تکراری بودند ← فقط نسخه‌ی `UserKit` مانده.
- فایل‌های مشترک: `SwissTheme` و `SmsScreen` از پروژه‌ی کامپایل‌شده‌ی اول (اصلاح‌های کامپایل حفظ شد)، و `SchoolModels` / `CommsModels` / `SecurityModels`
  از نسخه‌ی کارکنان (فقط افزودنی: نقش‌ها و کاربران مدیر/حسابدار/منشی، متدهای ارسال گفت‌وگو، `actorName`).

## پوسته‌ی کارکنان (غیررییس) و RBAC سمت کلاینت

صفحه‌ی هر کارمند از **مجوزهای او** ساخته می‌شود، نه از نام نقش.

| بخش | مسیر | نقش |
|---|---|---|
| مدل دسترسی | `core/access/Access.kt` | `Scope` (O/C/S)، `Grant`، `AccessPolicy`، `RolePresets` (پیوست الف spec)، `AccessSession` |
| قراردادها | `core/access/StaffContracts.kt` | `StaffRoute`/`StaffNav`، `CalendarSource`، `AttentionSource`، `StaffAudit` |
| ساخت حساب از نقش | `core/access/StaffAccounts.kt` | از نقش‌های واقعی کاربر در `SchoolStore` مجوز+دامنه می‌سازد (استاد = دوره‌های خودش، مبصر = دوره‌ای که مبصر آن است). با اتصال به سرور از `/me/access` ساخته می‌شود |
| ثبت ویژگی‌ها | `feature/shell/StaffFeatures.kt` | قانون «نمایش در منو» برای هر ویژگی |
| پوسته | `feature/shell/StaffShell.kt` | نوار شناور پویا + پشته‌ی مسیر + `FeatureHost` (بررسی دوباره‌ی مجوز) |
| ریشه | `app/AppRoot.kt` | ورود یکپارچه ← بر اساس نقش: رییس `HomeShell`، کارکنان `StaffShell`، دانشجو/والد `UserApp` |

اصول:
- هر صفحه امضای یکسان `XxxScreen(env: StaffEnv, route: StaffRoute)` دارد و هر اقدام را با `policy.can(key, courseId)` می‌سنجد.
- **خانه و تقویم** فقط به `CalendarSource`/`AttentionSource` وابسته‌اند؛ هر feature منبع خودش را می‌دهد.
- استورها حالت درون‌حافظه‌ای (Compose snapshot state) دارند و خروجی تغییرها `String?` است (null = موفق).
- ویرایش پس از ثبت (حضور، نمره، آزمون) همیشه «دلیل» + نسخه‌ی جدید دارد؛ پرداخت و امتیاز با رکورد جبرانی اصلاح می‌شوند.
- حقوق: محاسبه‌کننده ≠ تصمیم‌گیرنده (تفکیک وظایف).
- اتصال به بک‌اند: StaffAccount از `/me/access` ساخته می‌شود و استورها پشت Repository قرار می‌گیرند؛ سرور مرجع نهایی مجوز است.

ورود آزمایشی: برچسب‌های «حساب‌های آزمایشی» صفحه‌ی ورود؛ گذرواژه‌ی همه‌ی کاربران `demo1234` و رییس `owner1234`.
