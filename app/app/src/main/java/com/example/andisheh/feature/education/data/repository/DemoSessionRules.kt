package com.example.andisheh.feature.education.data.repository

import com.example.andisheh.core.common.demoInt
import com.example.andisheh.core.model.Course
import com.example.andisheh.feature.education.domain.model.SessionMode

/** قاعده‌ی نمونه: جلسه‌های فیزیک و برنامه‌نویسی با شماره‌ی مضرب ۳ آنلاین‌اند. (فقط داده‌ی نمونه) */
internal fun demoSessionMode(category: String, number: Int): SessionMode =
    if ((category == "فیزیک" || category == "برنامه‌نویسی") && number % 3 == 0) SessionMode.ONLINE else SessionMode.IN_PERSON

/** شماره‌ی جلسه = ترتیب تاریخی در دوره (۱..n) */
internal fun sessionNumbers(course: Course): Map<String, Int> =
    course.sessions.sortedBy { it.date }.mapIndexed { i, s -> s.id to (i + 1) }.toMap()

private val TOPICS = mapOf(
    "ریاضی" to listOf("مجموعه‌ها و منطق", "توابع و نمودارها", "حد و پیوستگی", "مشتق و کاربردها", "ترکیبیات", "احتمال", "دنباله‌ها", "نامساوی‌ها"),
    "فیزیک" to listOf("سینماتیک", "دینامیک", "کار و انرژی", "نوسان و موج", "الکتریسیته ساکن", "جریان الکتریکی", "مغناطیس", "نور"),
    "برنامه‌نویسی" to listOf("متغیرها و انواع داده", "شرط‌ها", "حلقه‌ها", "توابع", "لیست‌ها و دیکشنری", "فایل‌ها", "شیءگرایی", "پروژه‌ی پایانی"),
    "رباتیک" to listOf("آشنایی با برد و حسگرها", "موتورها و درایور", "مدار و لحیم‌کاری", "برنامه‌ریزی ربات", "ربات مسیریاب", "پروژه‌ی تیمی"),
)

/** سرفصل نمونه؛ حدود نیمی از جلسه‌های آینده هنوز سرفصل ندارند */
internal fun demoTopic(category: String, number: Int, future: Boolean = false): String? {
    val list = TOPICS[category] ?: return null
    if (future && demoInt("topic-$category-$number", 2) == 0) return null
    return "جلسه‌ی ${number}: " + list[(number - 1) % list.size]
}
