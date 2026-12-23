package vn.nguyennquan.shopeevoucherhub.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import vn.nguyennquan.shopeevoucherhub.AppContainer

val LocalContainer = staticCompositionLocalOf<AppContainer> { error("Chưa có AppContainer") }

@Composable
inline fun <reified VM : ViewModel> hubViewModel(crossinline create: (AppContainer) -> VM): VM {
    val container = LocalContainer.current
    return viewModel(factory = viewModelFactory { initializer { create(container) } })
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Error(val message: String) : UiState<Nothing>
    data class Ready<T>(val data: T) : UiState<T>
}

abstract class HubViewModel(protected val container: AppContainer) : ViewModel() {
    private val retries = MutableStateFlow(0)

    fun retry() {
        retries.value++
    }

    /** Bọc luồng dữ liệu thành trạng thái Loading, Error, Ready. */
    protected fun <T> Flow<T>.asUiState(): StateFlow<UiState<T>> = retries.flatMapLatest {
        map<T, UiState<T>> { UiState.Ready(it) }
            .onStart { emit(UiState.Loading) }
            .catch { emit(UiState.Error("Không đọc được dữ liệu trên máy. ${it.message.orEmpty()}".trim())) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState.Loading)

    /** Chạy một thao tác của người dùng; lỗi được báo ra màn hình thay vì làm app dừng đột ngột. */
    protected fun act(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                say(e.message ?: "Có lỗi xảy ra, hãy thử lại")
            }
        }
    }

    protected fun say(message: String) {
        container.messages.tryEmit(message)
    }

    /** Phát giờ hiện tại, rồi phát lại vào đầu mỗi phút để trạng thái voucher luôn đúng khi màn hình đang mở. */
    protected fun minutes(): Flow<Long> = flow {
        while (true) {
            val now = container.clock()
            emit(now)
            delay(60_000 - now % 60_000)
        }
    }
}
