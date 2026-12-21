/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.domain.usecase

import com.globalsdr.data.receiver.ReceiverRepository
import com.globalsdr.domain.model.SdrReceiver
import kotlinx.coroutines.flow.Flow

class DiscoverReceivers(private val repository: ReceiverRepository) {
    fun observe(): Flow<List<SdrReceiver>> = repository.receivers

    suspend fun refresh(force: Boolean = false): Result<List<SdrReceiver>> = repository.refresh(force)
}

class TuneFrequency {
    suspend fun tune(frequencyHz: Long) {
        if (frequencyHz <= 0) throw IllegalArgumentException("frequency must be positive")
    }
}
