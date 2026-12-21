/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr

import android.app.Application
import org.maplibre.android.MapLibre
import org.maplibre.android.WellKnownTileServer

class GlobalSdrApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // MapLibre must be initialised before any MapView is inflated, otherwise
        // MapScreen throws MapLibreConfigurationException. No API key is needed
        // for the public demotiles style used by this app.
        MapLibre.getInstance(this, null, WellKnownTileServer.MapLibre)
        ServiceLocator.initialize(this)
    }
}
