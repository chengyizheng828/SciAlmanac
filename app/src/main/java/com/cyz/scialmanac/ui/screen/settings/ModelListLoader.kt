package com.cyz.scialmanac.ui.screen.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// Owned by the settings screen. Only the current request may update the picker.
internal class ModelListLoader(private val scope: CoroutineScope) {
    private var request: Job? = null
    var items by mutableStateOf<List<String>?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    fun refresh(load: suspend () -> List<String>) {
        request?.cancel()
        items = null
        error = null
        loading = true
        request = scope.launch {
            try {
                val result = load()
                if (isActive) items = result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (isActive) error = e.message ?: "未知错误"
            } finally {
                if (isActive) loading = false
            }
        }
    }

    fun cancel() {
        request?.cancel()
        request = null
        loading = false
    }
}
