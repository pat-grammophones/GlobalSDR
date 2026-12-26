/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.data.webradio

enum class ProfileSort { NAME, FREQUENCY }

private fun searchText(profile: WebradioProfile): String {
    val mhz = profile.frequencyHz / 1_000_000.0
    val khz = profile.frequencyHz / 1000.0
    return buildString {
        append(profile.name.lowercase())
        append(' ')
        append(profile.category.lowercase())
        append(' ')
        append(profile.description.lowercase())
        append(' ')
        append(profile.frequencyHz.toString())
        append(' ')
        append(String.format(java.util.Locale.US, "%.6f", mhz))
        append(' ')
        append(String.format(java.util.Locale.US, "%.1f", khz))
    }
}

fun filterProfiles(
    profiles: List<WebradioProfile>,
    query: String,
    category: String,
): List<WebradioProfile> {
    val q = query.trim().lowercase().replace(",", ".")
    return profiles.filter { p ->
        (category == "Alle" || category == "All" || p.category == category) &&
            (q.isEmpty() || searchText(p).contains(q))
    }
}

fun sortProfiles(profiles: List<WebradioProfile>, sort: ProfileSort): List<WebradioProfile> =
    when (sort) {
        ProfileSort.NAME -> profiles.sortedWith(
            compareBy({ it.name.lowercase() }, { it.frequencyHz }),
        )
        ProfileSort.FREQUENCY -> profiles.sortedWith(
            compareBy({ it.frequencyHz }, { it.name.lowercase() }),
        )
    }