/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.receiver

import com.globalsdr.domain.model.SdrReceiver

/**
 * Pure merge helper so deduplication can be unit tested without Android
 * framework classes. Sources are merged, de-duplicated by normalized URL hash,
 * and returned sorted by display name.
 */
object ReceiverMerge {
    fun merge(vararg sources: List<SdrReceiver>): List<SdrReceiver> {
        val merged = sources.toList()
            .flatten()
            .distinctBy { it.urlHash }
            .sortedBy { it.name.lowercase() }
        return merged
    }
}
