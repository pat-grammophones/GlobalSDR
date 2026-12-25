/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.globalsdr.data.receiver.ReceiverRepository
import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.ReceiverFilter
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.usecase.DiscoverReceivers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MapViewModel(
    private val discover: DiscoverReceivers,
    private val repository: ReceiverRepository,
) : ViewModel() {

    private val filterState = MutableStateFlow(ReceiverFilter())
    val filters: StateFlow<ReceiverFilter> = filterState

    val receivers = discover.observe().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    val filtered = combine(receivers, filters) { list, current ->
        // "Online only" is applied by the screen, which has the live check results.
        list.filter { current.copy(onlineOnly = false).matches(it) }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList(),
    )

    val lastRefresh = MutableStateFlow(0L)

    init {
        lastRefresh.value = repository.lastRefreshMillis()
        viewModelScope.launch {
            repository.initialize()
            discover.refresh()
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val before = repository.lastRefreshMillis()
            val result = discover.refresh(force = true)
            if (result.isSuccess && repository.lastRefreshMillis() > before) {
                lastRefresh.value = repository.lastRefreshMillis()
            }
        }
    }

    fun toggleProtocol(protocol: SdrProtocol) {
        val current = filterState.value.protocols
        filterState.value = filterState.value.copy(
            protocols = if (protocol in current) current - protocol else current + protocol,
        )
    }

    fun setBand(band: Band?) {
        filterState.value = filterState.value.copy(band = band)
    }

    fun setOnlineOnly(onlineOnly: Boolean) {
        filterState.value = filterState.value.copy(onlineOnly = onlineOnly)
    }
}
