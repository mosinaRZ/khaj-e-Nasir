package com.example.andisheh.feature.education.ui.state

import com.example.andisheh.feature.education.domain.model.ClassInfo
import java.time.LocalDateTime

internal data class MyClassesState(
    val isLoading: Boolean = true,
    val classes: List<ClassInfo> = emptyList(),
    val now: LocalDateTime = LocalDateTime.now(),
    /** ۰ همه، ۱ حضوری، ۲ آنلاین (بر اساس جلسه‌ی بعدیِ کلاس) */
    val filter: Int = 0,
)

internal data class ClassDetailState(
    val isLoading: Boolean = true,
    val info: ClassInfo? = null,
    val now: LocalDateTime = LocalDateTime.now(),
)
