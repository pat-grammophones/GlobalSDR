/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.util.Log
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import android.os.Handler
import android.os.Looper
import android.view.View
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.key
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.globalsdr.R
import com.globalsdr.ServiceLocator
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.StringKey
import com.globalsdr.i18n.Strings
import com.globalsdr.ui.receiver.RadioEmptyScreen
import com.globalsdr.ui.settings.PreferencesDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.globalsdr.data.receiver.ShareLinkParser
import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.ReceiverFilter
import com.globalsdr.domain.model.SdrProtocol
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.ui.map.MapViewModel
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

/**
 * A plain View drawn above the MapView. Compose drawing under an AndroidView
 * stays below the map surface, so markers are drawn here as a View overlay;
 * the MapLibre dot/annotation layers underneath are covered by these circles.
 */
class MarkerOverlayView(context: Context) : View(context) {
    var map: MapLibreMap? = null
    var receivers: List<SdrReceiver> = emptyList()
    private val handler = Handler(Looper.getMainLooper())
    private val redraw = object : Runnable {
        override fun run() {
            invalidate()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        handler.post(redraw)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(redraw)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: android.graphics.Canvas) {
        val m = map ?: return
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val stroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 2f * resources.displayMetrics.density
        }
        val density = resources.displayMetrics.density
        receivers.forEach { r ->
            val lat = r.lat ?: return@forEach
            val lon = r.lon ?: return@forEach
            val p = m.projection.toScreenLocation(LatLng(lat, lon))
            if (p.x in 0f..width.toFloat() && p.y in 0f..height.toFloat()) {
                val radius = 16f * density
                paint.color = if (r.online) android.graphics.Color.rgb(0, 230, 118) else android.graphics.Color.rgb(255, 82, 82)
                canvas.drawCircle(p.x, p.y, radius, paint)
                paint.color = android.graphics.Color.WHITE
                canvas.drawCircle(p.x, p.y, radius, stroke)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(onOpenReceiver: (SdrReceiver) -> Unit) {
    val viewModel = remember {
        MapViewModel(ServiceLocator.discoverReceivers, ServiceLocator.receiverRepository)
    }
    val receivers by viewModel.filtered.collectAsStateWithLifecycle()
    val allReceivers by viewModel.receivers.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val favorites by ServiceLocator.receiverRepository.favorites.collectAsStateWithLifecycle()
    val lastRefresh by viewModel.lastRefresh.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showList by remember { mutableStateOf(false) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var hasLocation by remember { mutableStateOf(false) }
    var showAddReceiver by remember { mutableStateOf(false) }
    var showPreferences by remember { mutableStateOf(false) }
    val strings = LocalStrings.current
    var deleteTarget by remember { mutableStateOf<SdrReceiver?>(null) }
    var newProtocol by remember { mutableStateOf(SdrProtocol.OPENWEBRX) }
    val scope = rememberCoroutineScope()
    var location by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    val mapView = remember { MapView(context) }
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var overlayView by remember { mutableStateOf<MarkerOverlayView?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var listenerAttached by remember { mutableStateOf(false) }
    var cameraInitialized by remember { mutableStateOf(false) }
    var currentReceivers by remember { mutableStateOf<List<SdrReceiver>>(emptyList()) }
    val onlineOverrides = remember { mutableStateMapOf<String, Boolean>() }
    val displayReceivers = remember(receivers, onlineOverrides.size) {
        receivers.map { r ->
            if (onlineOverrides.containsKey(r.url)) r.copy(online = onlineOverrides.getValue(r.url)) else r
        }
    }
    var query by remember { mutableStateOf("") }
    var countryFilter by remember { mutableStateOf<String?>(null) }
    var statusFilter by remember { mutableStateOf(0) }
    var sortBy by remember { mutableStateOf(0) }
    var sortMenu by remember { mutableStateOf(false) }
    var countryMenu by remember { mutableStateOf(false) }
    var statusMenu by remember { mutableStateOf(false) }
    var selectedReceiver by remember { mutableStateOf<SdrReceiver?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasLocation = granted
        if (granted) location = lastKnownLocation(context)
    }

    DisposableEffect(Unit) {
        mapView.onCreate(null)
        mapView.onStart()
        mapView.onResume()
        mapView.getMapAsync { libMap ->
            map = libMap
            libMap.setStyle(Style.Builder().fromUri(STYLE_URL)) {
                styleReady = true
            }
        }
        onDispose {
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    val countries = remember(displayReceivers) {
        displayReceivers.mapNotNull { it.country }.distinct().sorted()
    }
    val visible = remember(
        displayReceivers, location, hasLocation, favorites, favoritesOnly,
        query, countryFilter, statusFilter, sortBy,
    ) {
        var list = if (favoritesOnly) displayReceivers.filter { it.urlHash in favorites } else displayReceivers
        val q = query.trim().lowercase()
        if (q.isNotEmpty()) {
            list = list.filter {
                it.name.lowercase().contains(q) ||
                    it.host.lowercase().contains(q) ||
                    it.city?.lowercase()?.contains(q) == true ||
                    it.country?.lowercase()?.contains(q) == true
            }
        }
        countryFilter?.let { country ->
            list = list.filter { it.country.equals(country, ignoreCase = true) }
        }
        list = when (statusFilter) {
            1 -> list.filter { it.online }
            2 -> list.filter { !it.online }
            else -> list
        }
        val currentLocation = location
        if (hasLocation && currentLocation != null) {
            val (lat, lon) = currentLocation
            list.sortedBy { distanceMeters(lat, lon, it.lat, it.lon) }
        } else {
            when (sortBy) {
                1 -> list.sortedWith(compareBy({ it.country.orEmpty().lowercase() }, { it.name.lowercase() }))
                2 -> list.sortedWith(compareBy({ if (it.online) 0 else 1 }, { it.name.lowercase() }))
                else -> list.sortedBy { it.name.lowercase() }
            }
        }
    }

    LaunchedEffect(displayReceivers) {
        currentReceivers = displayReceivers
    }

    // Probe receivers in the background so marker colour reflects whether they
    // actually answer, not just the stale "online" flag from the directory.
    LaunchedEffect(receivers) {
        if (onlineOverrides.isNotEmpty()) return@LaunchedEffect
        scope.launch {
            receivers.chunked(24).forEach { chunk ->
                val results = coroutineScope {
                    chunk.map { r ->
                        async(Dispatchers.IO) {
                            val ok = runCatching {
                                withTimeout(2500) { ServiceLocator.receiverRepository.healthCheck(r) }
                            }.getOrDefault(false)
                            r.url to ok
                        }
                    }.awaitAll()
                }
                results.forEach { (url, ok) -> onlineOverrides[url] = ok }
                val onlineCount = results.count { it.second }
                Log.d(
                    "MapTap",
                    "checked=${onlineOverrides.count()} online=$onlineCount chunk=${chunk.size}",
                )
            }
        }
    }

    LaunchedEffect(visible, selectedReceiver?.id, map, styleReady) {
        if (styleReady) {
            map?.style?.let { style ->
                renderReceivers(style, map, visible, onOpenReceiver, selectedReceiver?.id)
            }
        }
    }

    LaunchedEffect(map, styleReady) {
        val currentMap = map
        if (styleReady && currentMap != null && !listenerAttached) {
            listenerAttached = true
            currentMap.addOnMapClickListener { latLng ->
                val tap = queryTap(currentMap, latLng, currentReceivers) ?: return@addOnMapClickListener false
                Log.d("MapTap", "tap=$latLng cluster=${tap.cluster} receiver=${tap.receiver?.name}")
                if (tap.cluster) {
                    val zoom = maxOf(currentMap.cameraPosition.zoom.toDouble() + 1.0, 2.0)
                    currentMap.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, zoom), 300)
                } else {
                    tap.receiver?.let { selectedReceiver = it }
                }
                true
            }
        }
    }

    // Refresh on a slow cadence so markers stay current without hammering the
    // directory servers; the repository also caches its own results.
    LaunchedEffect(Unit) {
        while (true) {
            delay(30 * 60_000L)
            viewModel.refresh()
        }
    }

    // The style callback can fire before the style is fully loaded and layers
    // added then may be dropped. Re-apply once the style has settled, then
    // frame the world once.
    LaunchedEffect(map, styleReady) {
        val currentMap = map ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        delay(2000)
        val style = currentMap.style ?: return@LaunchedEffect
        renderReceivers(style, currentMap, visible, onOpenReceiver, selectedReceiver?.id)
        if (!cameraInitialized) {
            cameraInitialized = true
            val points = visible.mapNotNull { r ->
                if (r.lat != null && r.lon != null) LatLng(r.lat!!, r.lon!!) else null
            }
            if (points.size >= 2) {
                val boundsBuilder = LatLngBounds.Builder()
                points.forEach { boundsBuilder.include(it) }
                val bounds = boundsBuilder.build()
                currentMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 80), 800)
            } else if (points.size == 1) {
                currentMap.animateCamera(CameraUpdateFactory.newLatLngZoom(points.first(), 6.0), 800)
            } else {
                currentMap.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(20.0, 10.0), 2.0))
            }
            Log.d("MapTap", "camera points=${points.size} zoom=${currentMap.cameraPosition.zoom}")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(R.drawable.global_sdr_logo),
                            contentDescription = "GlobalSDR",
                            modifier = Modifier.size(32.dp),
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { showPreferences = true }) {
                        Text(strings[StringKey.SettingsButton])
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            FilterBar(
                selected = filters,
                onToggleProtocol = viewModel::toggleProtocol,
                onBand = viewModel::setBand,
                onOnlineOnly = viewModel::setOnlineOnly,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                singleLine = true,
                placeholder = { Text(strings[StringKey.SearchHint]) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        TextButton(onClick = { query = "" }) { Text("✕") }
                    }
                },
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    MenuButton(
                        text = strings[StringKey.SortBy],
                        onClick = { sortMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                        DropdownMenuItem(text = { Text(strings[StringKey.SortName]) }, onClick = { sortBy = 0; sortMenu = false })
                        DropdownMenuItem(text = { Text(strings[StringKey.SortCountry]) }, onClick = { sortBy = 1; sortMenu = false })
                        DropdownMenuItem(text = { Text(strings[StringKey.SortAvailability]) }, onClick = { sortBy = 2; sortMenu = false })
                    }
                }
                MenuButton(
                    text = countryFilter ?: strings[StringKey.CountryFilter],
                    onClick = { countryMenu = true },
                    modifier = Modifier.weight(1f),
                )
                Box(Modifier.weight(1f)) {
                    val statusLabel = when (statusFilter) {
                        1 -> strings[StringKey.StatusOnline]
                        2 -> strings[StringKey.StatusOffline]
                        else -> strings[StringKey.StatusAll]
                    }
                    MenuButton(
                        text = "${strings[StringKey.StatusFilter]}: $statusLabel",
                        onClick = { statusMenu = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    DropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                        DropdownMenuItem(text = { Text(strings[StringKey.StatusAll]) }, onClick = { statusFilter = 0; statusMenu = false })
                        DropdownMenuItem(text = { Text(strings[StringKey.StatusOnline]) }, onClick = { statusFilter = 1; statusMenu = false })
                        DropdownMenuItem(text = { Text(strings[StringKey.StatusOffline]) }, onClick = { statusFilter = 2; statusMenu = false })
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuButton(
                    text = if (showList) strings[StringKey.ListView] else strings[StringKey.MapView],
                    onClick = { showList = !showList },
                    modifier = Modifier.weight(1f),
                )
                MenuButton(
                    text = if (hasLocation) strings[StringKey.NearMeActive] else strings[StringKey.NearMe],
                    onClick = {
                        if (hasLocation) {
                            hasLocation = false
                            location = null
                        } else {
                            permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                MenuButton(strings[StringKey.Refresh], onClick = { viewModel.refresh() }, modifier = Modifier.weight(1f))
                MenuButton(strings[StringKey.Add], onClick = { showAddReceiver = true }, modifier = Modifier.weight(1f))
                MenuButton(
                    text = if (favoritesOnly) strings[StringKey.All] else strings[StringKey.Favorites],
                    onClick = { favoritesOnly = !favoritesOnly },
                    modifier = Modifier.weight(1f),
                )
            }
            Box(Modifier.weight(1f)) {
                if (allReceivers.isEmpty()) {
                    RadioEmptyScreen(onSearchServers = { viewModel.refresh() })
                } else if (showList) {
                    if (visible.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(strings[StringKey.NoMatches], style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                strings[StringKey.EmptyHint],
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
                            items(visible, key = { it.urlHash }) { receiver ->
                                ReceiverTile(
                                    receiver = receiver,
                                    onOpenReceiver = onOpenReceiver,
                                    onInfo = { selectedReceiver = it },
                                    isSelected = receiver.id == selectedReceiver?.id,
                                    isFavorite = receiver.urlHash in favorites,
                                    onToggleFavorite = { scope.launch { ServiceLocator.receiverRepository.toggleFavorite(receiver.urlHash) } },
                                    onDelete = { deleteTarget = it },
                                )
                            }
                        }
                    }
                } else {
                    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
                    AndroidView(
                        factory = { ctx -> MarkerOverlayView(ctx).also { overlayView = it } },
                        modifier = Modifier.fillMaxSize(),
                    )
                    LaunchedEffect(map, receivers) {
                        overlayView?.let {
                            it.map = map
                            it.receivers = receivers
                            it.invalidate()
                        }
                    }
                    if (visible.isEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(strings[StringKey.NoMatches], style = MaterialTheme.typography.titleMedium)
                            Text(
                                strings[StringKey.EmptyHint],
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    text = if (visible.isEmpty() && allReceivers.isNotEmpty()) {
                        strings[StringKey.NoMatches]
                    } else {
                        strings[StringKey.ReceiversSummary].format(visible.size)
                    },
                    style = MaterialTheme.typography.labelMedium,
                )
                Text(
                    text = if (lastRefresh > 0L) {
                        strings[StringKey.LastUpdated].format(formatTime(lastRefresh))
                    } else {
                        strings[StringKey.NeverUpdated]
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showAddReceiver) {
        var name by remember { mutableStateOf("") }
        var host by remember { mutableStateOf("") }
        var port by remember { mutableStateOf("8073") }
        var link by remember { mutableStateOf("") }
        val parsedLink = remember(link, host, port) {
            runCatching {
                val raw = link.trim()
                val withScheme = if (raw.startsWith("#")) {
                    val h = host.trim().ifEmpty { "localhost" }
                    val p = port.trim().ifEmpty { "80" }
                    "http://$h:$p/$raw"
                } else raw
                ShareLinkParser.parse(withScheme)
            }.getOrNull()
        }
        val resolvedHost = parsedLink?.host ?: host.trim()
        val resolvedPort = parsedLink?.port ?: port.trim().toIntOrNull()
        val canAdd = resolvedHost.isNotEmpty() && resolvedPort != null
        AlertDialog(
            onDismissRequest = { showAddReceiver = false },
            title = { Text(strings[StringKey.AddReceiver]) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings[StringKey.FieldName]) })
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text(strings[StringKey.FieldHost]) })
                    OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text(strings[StringKey.FieldPort]) })
                    OutlinedTextField(value = link, onValueChange = { link = it }, label = { Text(strings[StringKey.FieldLink]) })
                    Text(strings[StringKey.LabelProtocol], style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        SdrProtocol.entries.forEach { p ->
                            TextButton(onClick = { newProtocol = p }) { Text(p.name) }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val p = resolvedPort ?: return@TextButton
                        if (canAdd) {
                            scope.launch {
                                ServiceLocator.receiverRepository.addUserReceiver(
                                    name = name.trim(),
                                    host = resolvedHost,
                                    port = p,
                                    protocol = parsedLink?.protocol ?: newProtocol,
                                    frequencyHz = parsedLink?.frequencyHz,
                                    mode = parsedLink?.mode,
                                    squelch = parsedLink?.squelch,
                                )
                            }
                        }
                        showAddReceiver = false
                    },
                    enabled = canAdd,
                ) { Text(strings[StringKey.Add]) }
            },
            dismissButton = { TextButton(onClick = { showAddReceiver = false }) { Text(strings[StringKey.Cancel]) } },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(strings[StringKey.RemoveReceiverTitle]) },
            text = { Text(strings[StringKey.RemoveReceiverMessage].format(target.name)) },
            confirmButton = {
                TextButton(onClick = {
                    val hash = target.urlHash
                    deleteTarget = null
                    scope.launch { ServiceLocator.receiverRepository.removeUserReceiver(hash) }
                }) { Text(strings[StringKey.Remove]) }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text(strings[StringKey.Cancel]) } },
        )
    }

    if (showPreferences) {
        PreferencesDialog(onDismiss = { showPreferences = false })
    }

    if (countryMenu) {
        AlertDialog(
            onDismissRequest = { countryMenu = false },
            title = { Text(strings[StringKey.CountryFilter]) },
            text = {
                LazyColumn(Modifier.height(360.dp)) {
                    item {
                        TextButton(onClick = { countryFilter = null; countryMenu = false }) {
                            Text(strings[StringKey.AllCountries])
                        }
                    }
                    items(countries, key = { it }) { country ->
                        TextButton(onClick = { countryFilter = country; countryMenu = false }) {
                            Text(country, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { countryMenu = false }) { Text(strings[StringKey.Close]) } },
        )
    }

    selectedReceiver?.let { receiver ->
        ServerInfoSheet(
            receiver = receiver,
            isFavorite = receiver.urlHash in favorites,
            onToggleFavorite = { scope.launch { ServiceLocator.receiverRepository.toggleFavorite(receiver.urlHash) } },
            onConnect = {
                selectedReceiver = null
                onOpenReceiver(receiver)
            },
            onClose = { selectedReceiver = null },
        )
    }
}

@Composable
private fun FilterChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

@Composable
private fun ProtocolChip(
    protocol: SdrProtocol,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(protocolLabel(protocol, strings)) },
        modifier = Modifier.height(40.dp),
    )
}

@Composable
private fun BandChip(
    band: Band,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(bandLabel(band, strings)) },
        modifier = Modifier.height(40.dp),
    )
}

private fun protocolLabel(protocol: SdrProtocol, strings: Strings): String = when (protocol) {
    SdrProtocol.KIWI -> strings[StringKey.ProtocolKiwi]
    SdrProtocol.OPENWEBRX -> strings[StringKey.ProtocolOpenwebrx]
    SdrProtocol.WEBSDR -> strings[StringKey.ProtocolWebsdr]
    SdrProtocol.WEB888 -> strings[StringKey.ProtocolWeb888]
    SdrProtocol.FMDX -> strings[StringKey.ProtocolFmdx]
}

private fun bandLabel(band: Band, strings: Strings): String = when (band) {
    Band.HF -> strings[StringKey.BandHf]
    Band.VHF -> strings[StringKey.BandVhf]
    Band.UHF -> strings[StringKey.BandUhf]
    Band.FM -> strings[StringKey.BandFm]
}

@Composable
private fun OnlineOnlyChip(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(strings[StringKey.OnlineOnly]) },
        modifier = Modifier.height(40.dp),
    )
}

@Composable
private fun FilterBar(
    selected: ReceiverFilter,
    onToggleProtocol: (SdrProtocol) -> Unit,
    onBand: (Band?) -> Unit,
    onOnlineOnly: (Boolean) -> Unit,
) {
    val strings = LocalStrings.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Text(strings[StringKey.Filters], style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 460.dp) {
                FilterChipRow {
                    SdrProtocol.entries.forEach { protocol ->
                        ProtocolChip(
                            protocol = protocol,
                            selected = protocol in selected.protocols,
                            onClick = { onToggleProtocol(protocol) },
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChipRow {
                        SdrProtocol.entries.take(3).forEach { protocol ->
                            ProtocolChip(
                                protocol = protocol,
                                selected = protocol in selected.protocols,
                                onClick = { onToggleProtocol(protocol) },
                            )
                        }
                    }
                    FilterChipRow {
                        SdrProtocol.entries.drop(3).forEach { protocol ->
                            ProtocolChip(
                                protocol = protocol,
                                selected = protocol in selected.protocols,
                                onClick = { onToggleProtocol(protocol) },
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 360.dp) {
                FilterChipRow {
                    Band.entries.forEach { band ->
                        BandChip(
                            band = band,
                            selected = selected.band == band,
                            onClick = { onBand(if (selected.band == band) null else band) },
                        )
                    }
                    OnlineOnlyChip(
                        selected = selected.onlineOnly,
                        onClick = { onOnlineOnly(!selected.onlineOnly) },
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChipRow {
                        Band.entries.forEach { band ->
                            BandChip(
                                band = band,
                                selected = selected.band == band,
                                onClick = { onBand(if (selected.band == band) null else band) },
                            )
                        }
                    }
                    FilterChipRow {
                        OnlineOnlyChip(
                            selected = selected.onlineOnly,
                            onClick = { onOnlineOnly(!selected.onlineOnly) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(40.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}

@Composable
private fun ReceiverTile(
    receiver: SdrReceiver,
    onOpenReceiver: (SdrReceiver) -> Unit,
    onInfo: (SdrReceiver) -> Unit,
    isSelected: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onDelete: (SdrReceiver) -> Unit,
) {
    val strings = LocalStrings.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable { onInfo(receiver) },
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(receiver.name, style = MaterialTheme.typography.titleSmall)
            Text(
                "${protocolLabel(receiver.protocol, strings)} · ${receiver.displayLocation} · ${receiver.band?.let { bandLabel(it, strings) } ?: strings[StringKey.UnknownBand]}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(if (receiver.online) strings[StringKey.OnlineStatus] else strings[StringKey.OfflineUnknown], style = MaterialTheme.typography.labelSmall)
            Row(
                Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = { onOpenReceiver(receiver) }, modifier = Modifier.weight(1f)) { Text(strings[StringKey.Connect]) }
                TextButton(onClick = onToggleFavorite) { Text(if (isFavorite) "★" else "☆") }
            }
            if (receiver.source == "user") {
                TextButton(onClick = { onDelete(receiver) }, modifier = Modifier.padding(top = 2.dp)) { Text(strings[StringKey.Remove]) }
            }
        }
    }
}

private fun renderReceivers(
    style: Style?,
    map: MapLibreMap?,
    receivers: List<SdrReceiver>,
    onOpenReceiver: (SdrReceiver) -> Unit,
    selectedId: String?,
) {
    if (style == null) return
    val valid = receivers.filter { it.lat != null && it.lon != null }
    Log.d("MapTap", "render receivers=${receivers.size} valid=${valid.size} myServer=${valid.any { it.name == "My server" }}")
    if (valid.isEmpty()) return
    val features = valid.mapNotNull { receiver ->
        val lat = receiver.lat
        val lon = receiver.lon
        if (lat == null || lon == null) null else Feature.fromGeometry(
            Point.fromLngLat(lon, lat),
            com.google.gson.JsonObject().apply {
                addProperty("id", receiver.id)
                addProperty("protocol", receiver.protocol.name)
                addProperty("name", receiver.name)
                addProperty("online", receiver.online)
                addProperty("selected", receiver.id == selectedId)
                addProperty("status", if (receiver.online) "active" else "inactive")
            },
        )
    }
    val geoJson = FeatureCollection.fromFeatures(features)
    // Drop marker layers/source from an older build or a previous style so
    // duplicates cannot paint over the new markers. The source is updated
    // in place when it already exists: re-adding it crashed the app with
    // CannotAddSourceException when renderReceivers ran twice concurrently.
    listOf(
        "clusters", "cluster-hits", "cluster-counts",
        "points-KIWI", "points-OPENWEBRX", "points-WEBSDR", "points-WEB888", "points-FMDX",
        "dots-KIWI", "dots-OPENWEBRX", "dots-WEBSDR", "dots-WEB888", "dots-FMDX",
        "hits-KIWI", "hits-OPENWEBRX", "hits-WEBSDR", "hits-WEB888", "hits-FMDX",
        "receiver-dots", "receiver-hits", "receiver-selected", "raw-dot",
        // MapLibre's annotation points layer painted black markers over the
        // receiver dots; drop it so the bright dots are the visible markers.
        "org.maplibre.annotations.points",
    ).forEach { runCatching { style.removeLayer(it) } }
    runCatching { style.removeSource("receivers") }
    runCatching { style.removeSource("receivers-raw") }

    // One non-clustered source/layer: markers are visible at every zoom,
    // including the world view, and each marker carries id/protocol/name for taps.
    val existingSource = style.getSource("receivers-raw") as? GeoJsonSource
    if (existingSource != null) {
        existingSource.setGeoJson(geoJson)
    } else {
        style.addSource(
            GeoJsonSource(
                "receivers-raw",
                geoJson,
                GeoJsonOptions(),
            ),
        )
    }
    val protocolColors = mapOf(
        "KIWI" to "#1B6B93",
        "OPENWEBRX" to "#2E7D6B",
        "WEBSDR" to "#D97A1E",
        "WEB888" to "#7B4FB5",
        "FMDX" to "#B23A3A",
    )
    // Solid bright green: the status expression was not honoured by this
    // MapLibre build and the dots painted black, so the markers are
    // unreadable. Status colours can be revisited once a solid fill proves.
    val colorExpression = Expression.literal("#00E676")
    style.addLayer(
        CircleLayer("receiver-dots", "receivers-raw").withProperties(
            PropertyFactory.circleColor(colorExpression),
            PropertyFactory.circleRadius(10f),
            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
            PropertyFactory.circleStrokeWidth(2f),
        ),
    )
    // Highlight ring for the server selected in the list or on the map.
    style.addLayer(
        CircleLayer("receiver-selected", "receivers-raw").withProperties(
            PropertyFactory.circleColor(
                Expression.match(
                    Expression.get("selected"),
                    Expression.literal(true),
                    Expression.literal("#FFC857"),
                    Expression.literal("rgba(0, 0, 0, 0)"),
                ),
            ),
            PropertyFactory.circleRadius(16f),
            PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
            PropertyFactory.circleStrokeWidth(3f),
        ),
    )
    Log.d("MapTap", "markers features=${features.size} geojson=${geoJson.toString().length}")
}

private val RECEIVER_LAYERS = listOf("receiver-dots")

/**
 * Draws the receiver markers as bright Compose circles on top of the map.
 * The MapLibre dot/annotation layers have repeatedly painted black markers
 * in this build; this overlay is drawn last so the markers are always visible
 * and tappable positions match the map projection.
 */
@Composable
fun MarkerOverlay(
    map: MapLibreMap?,
    receivers: List<SdrReceiver>,
    modifier: Modifier = Modifier,
) {
    var version by remember { mutableStateOf(0) }
    LaunchedEffect(map) {
        val m = map ?: return@LaunchedEffect
        while (true) {
            version++
            delay(500)
        }
    }
    key(version) {
        Canvas(modifier) {
            val m = map ?: return@Canvas
            receivers.forEach { r ->
                val lat = r.lat ?: return@forEach
                val lon = r.lon ?: return@forEach
                val p = m.projection.toScreenLocation(LatLng(lat, lon))
                if (p.x in 0f..size.width && p.y in 0f..size.height) {
                    val center = Offset(p.x, p.y)
                    val radius = 16.dp.toPx()
                    drawCircle(
                        color = if (r.online) Color(0xFF00E676) else Color(0xFFFF5252),
                        center = center,
                        radius = radius,
                    )
                    drawCircle(
                        color = Color.White,
                        center = center,
                        radius = radius,
                        style = Stroke(width = 2f * density),
                    )
                }
            }
        }
    }
}

/**
 * v13 has no per-layer click listeners, so taps are resolved by querying the
 * rendered point layers at the tapped position. A cluster zooms in; an
 * individual receiver opens it.
 */
private data class MapTap(val receiver: SdrReceiver?, val cluster: Boolean)

private fun queryTap(
    map: MapLibreMap?,
    point: LatLng,
    receivers: List<SdrReceiver>,
): MapTap? {
    if (map == null) return null
    val screen = map.projection.toScreenLocation(point)
    val features = RECEIVER_LAYERS.flatMap { layer ->
        runCatching { map.queryRenderedFeatures(screen, layer) }.getOrDefault(emptyList())
    }
    if (features.isEmpty()) {
        Log.d("MapTap", "no features at $point")
        return null
    }
    val isCluster = features.any { it.getProperty("cluster")?.asBoolean == true }
    val id = features.firstNotNullOfOrNull { it.getStringProperty("id") }
    Log.d("MapTap", "features=${features.size} cluster=$isCluster id=$id")
    if (isCluster) return MapTap(null, true)
    val receiver = receivers.firstOrNull { it.id == id } ?: return null
    return MapTap(receiver, false)
}

private fun formatTime(millis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))

private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double?, lon2: Double?): Double {
    if (lat2 == null || lon2 == null) return Double.MAX_VALUE
    val r = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
    return 2 * r * atan2(sqrt(a), sqrt(1 - a))
}

@SuppressLint("MissingPermission")
private fun lastKnownLocation(context: Context): Pair<Double, Double>? {
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    val provider = manager.getProviders(true).firstOrNull() ?: return null
    val location: Location? = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
    return location?.let { it.latitude to it.longitude }
}
