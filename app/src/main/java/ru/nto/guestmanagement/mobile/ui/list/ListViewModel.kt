package ru.nto.guestmanagement.mobile.ui.list

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import ru.nto.guestmanagement.mobile.data.ApiResult
import ru.nto.guestmanagement.mobile.data.RequestStatus
import ru.nto.guestmanagement.mobile.data.RequestSummary
import ru.nto.guestmanagement.mobile.data.RequestsApi
import ru.nto.guestmanagement.mobile.di.AppContainer
import ru.nto.guestmanagement.mobile.ui.refresh.RefreshGate

class ListViewModel(private val container: AppContainer) : ViewModel() {

    private val api = RequestsApi(container.httpClient)
    private val refreshGate = RefreshGate()

    var items by mutableStateOf<List<RequestSummary>?>(null)
        private set

    var filter by mutableStateOf<RequestStatus?>(null)
        private set

    var isLoading by mutableStateOf(false)
        private set

    var loadError by mutableStateOf(false)
        private set

    var isOffline by mutableStateOf(false)
        private set

    var sessionExpired by mutableStateOf(false)
        private set

    var loggedOut by mutableStateOf(false)
        private set

    fun refresh() {
        refreshGate.launch(viewModelScope) { load() }
    }

    fun selectFilter(newFilter: RequestStatus?) {
        if (newFilter == filter) return

        filter = newFilter
        items = null
        loadError = false
        isOffline = false

        refreshGate.cancel()
        refresh()
    }

    fun logout() {
        viewModelScope.launch {
            container.session.clear()
            loggedOut = true
        }
    }

    private suspend fun load() {
        val code = container.session.current()
        if (code == null) {
            endSession()
            return
        }

        isLoading = true
        val result = api.list(code, filter)
        isLoading = false

        if (result is ApiResult.Success) {
            items = result.value
            loadError = false
            isOffline = false
        } else if (result is ApiResult.Unauthorized) {
            endSession()
        } else {
            if (items == null) {
                loadError = true
            } else {
                isOffline = true
            }
        }
    }

    private suspend fun endSession() {
        container.session.clear()
        sessionExpired = true
    }
}