package com.example.andisheh.app.di

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.andisheh.feature.account.domain.model.StudentContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/**
 * ساخت ViewModel با کانتینر DI:
 * ```
 * val vm = appViewModel { c -> MyClassesViewModel(c) }
 * val vm = appViewModel(key = "class-$id") { c -> ClassDetailViewModel(c, id) }
 * ```
 * ViewModel به محدوده‌ی NavBackStackEntry/Activity وابسته است و با چرخش صفحه می‌ماند.
 */
@Composable
internal inline fun <reified VM : ViewModel> appViewModel(
    key: String? = null,
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = LocalAppContainer.current
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}

/**
 * پایه‌ی ViewModel های وابسته به دانشجوی فعال. با عوض شدن فرزند (والد)، جریان‌ها خودکار دوباره ساخته می‌شوند.
 */
internal abstract class StudentScopedViewModel(protected val container: AppContainer) : ViewModel() {

    /** زمینه‌ی فعلی (null تا انتخاب فرزند یا ورود) */
    protected val context: StateFlow<StudentContext?> = container.account.context

    /** مقدار لحظه‌ای برای عملیات نوشتن */
    protected val currentContext: StudentContext? get() = context.value

    /** برای هر دانشجوی فعال، جریان [block] را می‌سازد و با تغییر دانشجو عوض می‌کند */
    @OptIn(ExperimentalCoroutinesApi::class)
    protected fun <T> forStudent(block: (StudentContext) -> Flow<T>): Flow<T> =
        context.filterNotNull()
            .distinctUntilChanged { old, new -> old.studentId == new.studentId && old.actorId == new.actorId }
            .flatMapLatest(block)

    protected fun <T> Flow<T>.asState(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)
}
