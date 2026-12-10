package com.example.andisheh

import android.app.Application

/**
 * نقطه‌ی ورود فرایند. وقتی لایه‌ی data (Room / Retrofit / Sync) اضافه شد،
 * کانتینر وابستگی‌ها (app/di) از همین‌جا ساخته و نگهداری می‌شود.
 */
class AndishehApplication : Application()
