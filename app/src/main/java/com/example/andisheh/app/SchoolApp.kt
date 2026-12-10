package com.example.andisheh.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.andisheh.core.designsystem.LocalToast
import com.example.andisheh.core.designsystem.SwToastHost
import com.example.andisheh.core.designsystem.SwissTheme
import com.example.andisheh.app.di.LocalAppContainer
import kotlinx.coroutines.launch

/**
 * ریشه‌ی UI: تم سوئیسی (RTL) + تأمین LocalToast (Snackbar) + میزبان ناوبری (HomeShell).
 * Snackbar بالاتر از نوار شناور پایین (۶۴dp + حاشیه) نشان داده می‌شود.
 */
@Composable
internal fun SchoolApp(vm: AppViewModel = viewModel()) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val toast: (String) -> Unit = remember {
        { message ->
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                snackbar.showSnackbar(message)
            }
        }
    }

    SwissTheme {
        CompositionLocalProvider(LocalToast provides toast) {
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalAppContainer provides vm.container) {
                    AppRoot(vm)
                }
                SwToastHost(
                    state = snackbar,
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 96.dp),
                )
            }
        }
    }
}
