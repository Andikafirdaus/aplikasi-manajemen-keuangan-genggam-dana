package com.genggamdana.ui.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.genggamdana.R
import com.genggamdana.data.categories.CustomCategory
import com.genggamdana.data.dashboard.DashboardRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.util.UUID

data class CategoryUiState(val items: List<CustomCategory> = emptyList(), val loading: Boolean = false,
    val busy: Boolean = false, val error: Int? = null, val name: String = "", val type: String = "expense",
    val editing: Boolean = false, val original: CustomCategory? = null, val pending: CustomCategory? = null,
    val confirmed: Boolean = false, val archiveTarget: CustomCategory? = null)

class CategoryViewModel(private val uid: String, private val repository: DashboardRepository) : ViewModel() {
    private val mutable = MutableStateFlow(CategoryUiState())
    val state = mutable.asStateFlow()
    init {
        viewModelScope.launch {
            try { repository.categories(uid).collect { items -> mutable.update { it.copy(items = items) } } }
            catch (e: Exception) { if (e is CancellationException) throw e; mutable.update { it.copy(error = R.string.categories_load_error) } }
        }
        refresh()
    }
    fun refresh() {
        if (state.value.loading || state.value.busy) return
        mutable.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                withTimeout(30_000) { repository.refreshCategories(uid) }
                mutable.update {
                    if (it.confirmed) it.copy(loading = false, confirmed = false, pending = null, editing = false, archiveTarget = null)
                    else it.copy(loading = false)
                }
            } catch (e: Exception) {
                cancellation(e)
                mutable.update { it.copy(loading = false, error = if (it.confirmed) R.string.categories_saved_refresh_error else R.string.categories_load_error) }
            }
        }
    }
    fun open(item: CustomCategory? = null) {
        if (state.value.busy || state.value.loading || state.value.pending != null) return
        mutable.update { it.copy(editing = true, original = item, name = item?.name.orEmpty(), type = item?.type ?: "expense", error = null) }
    }
    fun change(name: String = state.value.name, type: String = state.value.type) {
        if (state.value.busy || state.value.pending != null) return
        mutable.update { it.copy(name = name, type = if (it.original == null) type else it.type, error = null) }
    }
    fun cancel() {
        // Keep an uncertain submission and its ID available for retry until it is confirmed.
        if (!state.value.busy && !state.value.loading && !state.value.confirmed && state.value.pending == null) mutable.update {
            it.copy(editing = false, archiveTarget = null, pending = null, original = null, error = null) }
    }
    fun archive(item: CustomCategory) {
        if (!state.value.busy && !state.value.loading && state.value.pending == null) mutable.update { it.copy(archiveTarget = item, original = item, error = null) }
    }
    fun save() {
        val current = state.value
        if (current.busy || current.loading || current.confirmed) return
        val desired = current.pending ?: current.archiveTarget?.copy(archived = true) ?: CustomCategory(uid,
            current.original?.categoryId ?: "custom_${UUID.randomUUID()}", current.name.trim(), current.type,
            current.original?.archived ?: false)
        try { desired.validate() } catch (_: Exception) { mutable.update { it.copy(error = R.string.categories_name_error) }; return }
        mutable.update { it.copy(pending = desired, busy = true, error = null) }
        viewModelScope.launch {
            try {
                withTimeout(30_000) { repository.saveCategory(current.original, desired) }
                mutable.update { it.copy(busy = false, confirmed = true) }
                refresh()
            } catch (e: Exception) {
                cancellation(e)
                mutable.update { it.copy(busy = false, error = R.string.categories_save_error) }
            }
        }
    }
    private fun cancellation(e: Exception) {
        if (e is CancellationException && e !is TimeoutCancellationException) throw e
    }
}
