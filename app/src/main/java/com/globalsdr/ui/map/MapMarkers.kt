/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.globalsdr.domain.model.SdrReceiver
import com.google.gson.JsonObject
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val SOURCE_ID = "receivers"
private const val LAYER_ACTIVE = "pins-active"
private const val LAYER_INACTIVE = "pins-inactive"
private const val LAYER_SELECTED = "pin-selected"
private const val ICON_ACTIVE = "pin-green"
private const val ICON_INACTIVE = "pin-red"
private const val ICON_SELECTED = "pin-selected-yellow"

private const val ACTIVE = "active"
private const val SELECTED = "selected"

private const val PIN_WIDTH_DP = 16f
private const val PIN_HEIGHT_DP = 22f
private const val SELECTED_SCALE = 1.4f
private const val TAP_RADIUS_DP = 16f

/** Draws one pin per receiver: green if active, red if not, yellow if selected. */
internal fun renderReceivers(
    style: Style,
    density: Float,
    receivers: List<SdrReceiver>,
    selectedId: String?,
) {
    val features = receivers.mapNotNull { receiver ->
        val lat = receiver.lat ?: return@mapNotNull null
        val lon = receiver.lon ?: return@mapNotNull null
        val properties = JsonObject().apply {
            addProperty("id", receiver.id)
            // Text rather than Boolean, so layer filters stay simple string matches.
            addProperty(ACTIVE, if (receiver.online) "yes" else "no")
            addProperty(SELECTED, if (receiver.id == selectedId) "yes" else "no")
        }
        Feature.fromGeometry(Point.fromLngLat(lon, lat), properties)
    }
    val collection = FeatureCollection.fromFeatures(features)

    val source = style.getSourceAs<GeoJsonSource>(SOURCE_ID)
    if (source != null) {
        source.setGeoJson(collection)
    } else {
        style.addSource(GeoJsonSource(SOURCE_ID, collection))
    }

    addPinLayer(style, density, LAYER_INACTIVE, ICON_INACTIVE, "#D93025", ACTIVE, "no")
    addPinLayer(style, density, LAYER_ACTIVE, ICON_ACTIVE, "#2E9E44", ACTIVE, "yes")
    addPinLayer(style, density, LAYER_SELECTED, ICON_SELECTED, "#FFC857", SELECTED, "yes", SELECTED_SCALE)
}

/** Returns the id of the receiver pin at, or close to, the tapped position. */
internal fun receiverIdAt(map: MapLibreMap, position: LatLng, density: Float): String? {
    val tap = map.projection.toScreenLocation(position)
    val radius = TAP_RADIUS_DP * density
    val area = RectF(tap.x - radius, tap.y - radius, tap.x + radius, tap.y + radius)
    // Query the topmost layer first, so the pin the user can see wins.
    return listOf(LAYER_SELECTED, LAYER_ACTIVE, LAYER_INACTIVE).firstNotNullOfOrNull { layer ->
        map.queryRenderedFeatures(area, layer).firstOrNull()?.getStringProperty("id")
    }
}

private fun addPinLayer(
    style: Style,
    density: Float,
    layerId: String,
    iconId: String,
    color: String,
    property: String,
    value: String,
    scale: Float = 1f,
) {
    if (style.getLayer(layerId) != null) return
    style.addImage(iconId, pinBitmap(density * scale, Color.parseColor(color)))
    style.addLayer(
        SymbolLayer(layerId, SOURCE_ID)
            .withProperties(
                PropertyFactory.iconImage(iconId),
                PropertyFactory.iconAnchor(Property.ICON_ANCHOR_BOTTOM),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            )
            .withFilter(Expression.eq(Expression.get(property), value)),
    )
}

/** A teardrop pin whose tip is at the bottom centre of the bitmap. */
private fun pinBitmap(density: Float, fill: Int): Bitmap {
    val width = PIN_WIDTH_DP * density
    val height = PIN_HEIGHT_DP * density
    val edge = density
    val bitmap = Bitmap.createBitmap(width.toInt(), height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val outline = Path().apply {
        moveTo(width / 2, height - edge)
        cubicTo(width * 0.35f, height * 0.70f, edge, height * 0.55f, edge, width / 2)
        arcTo(RectF(edge, edge, width - edge, width - edge), 180f, 180f, false)
        cubicTo(width - edge, height * 0.55f, width * 0.65f, height * 0.70f, width / 2, height - edge)
        close()
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = fill
    canvas.drawPath(outline, paint)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = edge
    paint.color = Color.WHITE
    canvas.drawPath(outline, paint)
    paint.style = Paint.Style.FILL
    canvas.drawCircle(width / 2, width / 2, width * 0.15f, paint)
    return bitmap
}
