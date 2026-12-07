package com.mygoods.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mygoods.core.*
import com.mygoods.data.InventoryRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class Notice(val text: String)

class GoodsViewModel(val repository: InventoryRepository) : ViewModel() {
    val data = repository.data
    val busy = MutableStateFlow(false)
    val loadError = MutableStateFlow<String?>(null)
    private val messages = Channel<Notice>(Channel.BUFFERED)
    val notices = messages.receiveAsFlow()
    private val preferenceWrites = Mutex()
    private var filterSave: Job? = null
    var pendingFilter by mutableStateOf<Filter?>(null, referentialEqualityPolicy())
        private set

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            loadError.value = null
            runCatching { repository.load() }
                .onFailure { loadError.value = it.message ?: "本地数据无法读取" }
        }
    }

    fun run(message: String? = null, done: () -> Unit = {}, action: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                action()
                message?.let { messages.send(Notice(it)) }
                done()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                messages.send(Notice(e.message ?: "操作未完成，请重试"))
            } finally {
                busy.value = false
            }
        }
    }

    fun change(message: String, done: () -> Unit = {}, transform: (Inventory) -> Inventory) =
        run(message, done) { repository.change(transform) }

    fun filter(filter: Filter) = saveFilter(filter, debounce = false)

    fun search(filter: Filter, query: String) =
        saveFilter(filter.copy(query = query), debounce = true)

    private fun saveFilter(filter: Filter, debounce: Boolean) {
        pendingFilter = filter
        filterSave?.cancel()
        filterSave =
            viewModelScope.launch {
                try {
                    if (debounce) delay(350)
                    writePreferences { it.copy(filter = filter) }
                } finally {
                    if (pendingFilter === filter) pendingFilter = null
                }
            }
    }

    // UI preferences never block navigation or trigger the operation progress indicator.
    // Transform the latest snapshot under the repository lock to preserve concurrent selections.
    fun preferences(update: (Preferences) -> Preferences) {
        viewModelScope.launch { writePreferences(update) }
    }

    private suspend fun writePreferences(update: (Preferences) -> Preferences) {
        try {
            preferenceWrites.withLock { repository.preferences(update) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            messages.send(Notice(e.message ?: "界面设置未能保存"))
        }
    }
}
