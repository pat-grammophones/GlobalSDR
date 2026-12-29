/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver



import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.globalsdr.audio.AudioControl
import com.globalsdr.audio.GainMode
import com.globalsdr.audio.PlaybackEngine
import com.globalsdr.data.frequency.FrequencyEntry
import com.globalsdr.data.frequency.FrequencyRepository
import com.globalsdr.data.receiver.ReceiverRepository
import com.globalsdr.data.protocol.OpenWebRxConnection
import com.globalsdr.data.protocol.SdrConnection
import com.globalsdr.data.protocol.SdrConnectionException
import com.globalsdr.data.protocol.WaterfallPalette
import com.globalsdr.domain.model.ConnectionState
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.FilterBandwidth
import com.globalsdr.domain.model.SdrReceiver
import com.globalsdr.domain.model.ServerBookmark
import com.globalsdr.domain.model.SpectrumFrame
import com.globalsdr.data.protocol.ConnectToReceiver
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

internal object SpectrumMapping {
    private const val FALLBACK_WIDTH_PX = 300f

    fun hzPerPx(spanHz: Long, widthPx: Int): Float =
        if (widthPx > 0) spanHz / widthPx.toFloat() else spanHz / FALLBACK_WIDTH_PX

    /** Frequency at horizontal pixel [x] for a waterfall centred on [centerHz].
     * Left edge is the lowest frequency, right edge the highest, matching the
     * spectrum trace, the ruler and the waterfall overlay.
     */
    fun freqAt(centerHz: Long, spanHz: Long, widthPx: Int, x: Float): Long {
        val w = if (widthPx > 0) widthPx else FALLBACK_WIDTH_PX.toInt()
        val hzPer = spanHz.toDouble() / w
        return (centerHz + (x.toDouble() - w / 2.0) * hzPer).toLong()
    }
}

/** Strongest non-zero bin; null when the row is empty or silent. */
internal fun strongestFrequencyIn(
    row: ByteArray?,
    centerHz: Long,
    spanHz: Long,
): Long? {
    if (row == null || row.isEmpty()) return null
    var best = 0
    var bestValue = row[0].toInt() and 0xff
    for (i in 1 until row.size) {
        val value = row[i].toInt() and 0xff
        if (value > bestValue) {
            bestValue = value
            best = i
        }
    }
    if (bestValue == 0) return null
    val fraction = if (row.size <= 1) 0.5f else best.toFloat() / (row.size - 1)
    return centerHz + ((fraction - 0.5f) * spanHz).toLong()
}

internal object DragMapping {
    /** Fine dragging factor: 10x smaller frequency steps than normal dragging. */
    const val FINE_FACTOR = 0.1

    /** Frequency change for [pixelMovement] at the start span/width. */
    fun frequencyChange(
        startSpanHz: Long,
        startWidthPx: Int,
        pixelMovement: Float,
        fine: Boolean,
    ): Double {
        if (startWidthPx <= 0 || startSpanHz <= 0) return 0.0
        val factor = if (fine) FINE_FACTOR else 1.0
        return pixelMovement.toDouble() * startSpanHz.toDouble() / startWidthPx.toDouble() * factor
    }

    /** New centre after a horizontal drag, computed from the drag start anchor. */
    fun newCenter(
        startCenterHz: Long,
        startSpanHz: Long,
        startWidthPx: Int,
        startX: Float,
        currentX: Float,
        fine: Boolean,
    ): Long {
        val change = frequencyChange(startSpanHz, startWidthPx, currentX - startX, fine)
        // Dragging right must raise the frequency, matching the marker drag and
        // the tap mapping. The old minus sign moved the pan the wrong way.
        return (startCenterHz + change).toLong()
    }
}

internal object ZoomSpan {
    const val MIN_HZ = 50_000L
    const val MAX_HZ = 20_000_000L

    /** Next span after [factor], clamped to the supported range. */
    fun next(oldSpanHz: Long, factor: Float, maxHz: Long = MAX_HZ): Long {
        val safeFactor = factor.coerceAtLeast(0.1f)
        return (oldSpanHz / safeFactor).toLong().coerceIn(MIN_HZ, maxHz.coerceAtLeast(MIN_HZ))
    }
}

internal object ZoomAnchor {
    /**
     * Center frequency that keeps [anchorHz] at the same relative position inside
     * the span when the span changes from [oldSpanHz] to [newSpanHz].
     */
    fun keepAnchor(oldSpanHz: Long, newSpanHz: Long, anchorHz: Long, centerHz: Long): Long {
        if (oldSpanHz <= 0L) return centerHz
        val frac = (anchorHz - centerHz).toDouble() / oldSpanHz
        return (anchorHz - frac * newSpanHz).toLong()
    }
}

/** A named band preset used by the BAND panel; the receiver must cover the centre. */
data class BandPreset(
    val id: String,
    val label: String,
    val centerHz: Long,
    val spanHz: Long,
)

val BAND_PRESETS = listOf(
    BandPreset("hf-7", "HF 7 MHz", 7_000_000L, 2_000_000L),
    BandPreset("hf-14", "HF 14 MHz", 14_000_000L, 3_000_000L),
    BandPreset("vhf-144", "VHF 144 MHz", 144_000_000L, 6_000_000L),
    BandPreset("uhf-433", "UHF 433 MHz", 433_000_000L, 20_000_000L),
    BandPreset("fm-98", "FM 98 MHz", 98_000_000L, 1_800_000L),
    BandPreset("fm-95", "FM 95 MHz", 95_000_000L, 2_000_000L),
)

internal object WaterfallMapping {
    fun strongestBinIndex(row: ByteArray): Int {
        if (row.isEmpty()) return 0
        var best = 0
        var bestValue = row[0].toInt() and 0xff
        for (i in 1 until row.size) {
            val value = row[i].toInt() and 0xff
            if (value > bestValue) {
                best = i
                bestValue = value
            }
        }
        return best
    }
}

sealed interface ReceiverError {
    data class OutOfRange(val frequencyHz: Long, val minHz: Long, val maxHz: Long) : ReceiverError
    data class Connect(val type: com.globalsdr.domain.model.FailureType, val alternatives: List<SdrReceiver>) : ReceiverError
    data class Generic(val technical: String?, val attempts: Int? = null) : ReceiverError
}

/**
 * Backoff for initial connects and for reconnects after a mid-stream drop.
 * Doubling with a ceiling keeps recovery quick without hammering a server
 * that is already down.
 */
internal object ReconnectPolicy {
    val delaysMs = longArrayOf(5_000L, 10_000L, 20_000L, 40_000L, 60_000L)
    const val MAX_ATTEMPTS = 5
}

class ReceiverViewModel(
    private val connect: ConnectToReceiver,
    private val playback: PlaybackEngine,
    private val frequencies: FrequencyRepository,
    private val repository: ReceiverRepository,
) : ViewModel() {

    var receiver by mutableStateOf<SdrReceiver?>(null)
        private set
    var state by mutableStateOf(ConnectionState.DISCONNECTED)
        private set
    var error by mutableStateOf<ReceiverError?>(null)
    var frequencyError by mutableStateOf<ReceiverError.OutOfRange?>(null)
        private set
    var alternatives by mutableStateOf<List<SdrReceiver>>(emptyList())
        private set
    var frequency by mutableLongStateOf(89_100_000L)
        private set
    var spanHz by mutableLongStateOf(3_000_000L)
        private set
    var centerHz by mutableLongStateOf(89_100_000L)
    var spectrumFrame by mutableStateOf<SpectrumFrame?>(null)
        private set
    var waterfallBinsAreDb by mutableStateOf(false)
        private set
    var mode by mutableStateOf(DemodMode.USB)
        private set

    var vfoAFreq by mutableLongStateOf(frequency)
        private set
    var vfoAMode by mutableStateOf(mode)
        private set
    var vfoBFreq by mutableLongStateOf(frequency)
        private set
    var vfoBMode by mutableStateOf(mode)
        private set
    var activeVfo by mutableStateOf('A')
        private set
    var stepHz by mutableLongStateOf(100L)
        private set
    var waterfallSpeed by mutableStateOf(1f)
        private set
    var waterfallContrast by mutableStateOf(1f)
        private set
    /** Waterfall dB window (low/high) shown by the renderer. */
    var waterfallMinDb by mutableStateOf(-120f)
        private set
    var waterfallMaxDb by mutableStateOf(-20f)
        private set
    /** Spectrum strip on/off for the current receiver. */
    var spectrumEnabled by mutableStateOf(true)
        private set
    /** Modulations the connected server advertised; empty when unreported. */
    var reportedModes by mutableStateOf<Set<String>>(emptySet())
        private set
    /** Per-receiver settings loaded from disk (null until the first open). */
    var settingsRemember by mutableStateOf(true)
        private set
    var peakDb by mutableStateOf(-120f)
        private set
    var sMeter by mutableStateOf(0f)
        private set
    var notch by mutableStateOf(AudioControl.notch)
        private set

    /** Active VFO difference; useful as a split/monitoring readout. */
    val splitHz: Long get() = abs(vfoAFreq - vfoBFreq)

    /** Active receiver filter bandwidth; symmetric around [frequency]. */
    var filterBandwidthHz by mutableStateOf(FilterBandwidth.defaultFor(mode))
        private set
    /** Waterfall height as a fraction of the available scope height, persisted per receiver. */
    var waterfallFraction by mutableStateOf(0.7f)
        private set
    var entries by mutableStateOf<List<FrequencyEntry>>(emptyList())
    var isReconnecting by mutableStateOf(false)
        private set
    var reconnectAttempt by mutableStateOf(0)
        private set

    var volume by mutableStateOf(AudioControl.volume)
        private set
    var muted by mutableStateOf(false)
        private set
    var squelch by mutableStateOf(-150)
        private set
    private var squelchUserSet = false

    private fun applySquelch(level: Int, userSet: Boolean? = null) {
        squelch = level.coerceIn(-150, 0)
        if (userSet != null) squelchUserSet = userSet
        AudioControl.squelch = squelch
    }
    var noiseReduction by mutableStateOf(AudioControl.noiseReduction)
        private set
    var noiseBlanker by mutableStateOf(AudioControl.noiseBlanker)
        private set
    var attenuation by mutableStateOf(AudioControl.attenuation)
        private set
    var gainMode by mutableStateOf(if (AudioControl.agc) GainMode.AUTO else GainMode.MANUAL)
        private set
    var gain by mutableStateOf(AudioControl.gain)
        private set
    var displayOffsetDb by mutableStateOf(0f)
        private set

    val waterfallRows: SnapshotStateList<ByteArray> = mutableStateListOf()
    val waterfallTimes: SnapshotStateList<Long> = mutableStateListOf()
    var waterfallVersion by mutableIntStateOf(0)
        private set
    /** Bumped when the receiver changes so the canvas clears the old image. */
    var waterfallReset by mutableIntStateOf(0)
        private set

    /** Full receiver band carried by the waterfall frames; the display range is separate. */
    var waterfallFullStartHz by mutableStateOf(0L)
        private set
    var waterfallFullSpanHz by mutableStateOf(0L)
        private set

    private val _bookmarks = MutableStateFlow<List<ServerBookmark>>(emptyList())
    val bookmarks: StateFlow<List<ServerBookmark>> = _bookmarks.asStateFlow()
    /** Local per-server bookmarks (save/rename/delete), separate from server bookmarks. */
    private val _localBookmarks = MutableStateFlow<List<ReceiverRepository.AppBookmark>>(emptyList())
    val localBookmarks: StateFlow<List<ReceiverRepository.AppBookmark>> = _localBookmarks.asStateFlow()
    private var displayInitialized = false
    private var sMeterSmooth = 0f
    private var waterfallRowCounter = 0
    private var pendingBand: BandPreset? = null

    // The waterfall is displayed on a fixed 20 rows/s cadence. Servers often
    // send fewer rows (this one ~16/s), so missing rows are filled with blended
    // rows between the previous and new real row instead of stalling the scroll.
    private var lastWaterfallRow: ByteArray? = null
    private var lastWaterfallTime = 0L
    private var waterfallAccMs = 0L

    private var connection: SdrConnection? = null
    private var collectionJob: Job? = null
    private var autoReconnectJob: Job? = null
    private var connectJob: Job? = null
    private var autoReconnectExhausted = false
    private var userStopped = false
    private var targetHash: String? = null
    private var restoreDone = false
    private var pendingTuning: Pair<Long, DemodMode>? = null
    private var bandwidthJob: Job? = null
    private var pendingBandwidthHz: Int? = null
    private var pendingView: Pair<Long, Long>? = null
    private var persistJob: Job? = null

    init {
        viewModelScope.launch {
            frequencies.entries.collect { entries = it }
        }
    }

    fun open(receiver: SdrReceiver, tuneTo: Pair<Long, DemodMode>? = null) {
        // Retuning an already-streaming receiver (marker/link) must not drop and
        // reopen the connection: that would cut the audio and can fail on a
        // busy server. Just retune in place. Compare by URL: the link flow
        // may hand us a fresh instance for the same server.
        if (tuneTo != null && receiver.urlHash == this.receiver?.urlHash && connection != null &&
            state == ConnectionState.STREAMING && !userStopped
        ) {
            tune(tuneTo.first, tuneTo.second)
            return
        }
        this.receiver = receiver
        targetHash = receiver.urlHash
        restoreDone = false
        pendingTuning = tuneTo
        error = null
        frequencyError = null
        // Drop the previous receiver's waterfall immediately; the new connection
        // starts filling fresh rows and the canvas clears its old bitmap.
        spectrumFrame = null
        waterfallRows.clear()
        waterfallTimes.clear()
        waterfallVersion = 0
        waterfallReset++
        waterfallFullStartHz = 0
        waterfallFullSpanHz = 0
        val savedFraction = repository.loadWaterfallFraction(receiver.urlHash)
        // Keep the waterfall tall enough to be useful on short screens; the
        // user can still drag it shorter afterwards.
        waterfallFraction = (savedFraction ?: 0.7f).coerceIn(0.6f, 0.98f)
        displayInitialized = false
        lastWaterfallRow = null
        lastWaterfallTime = 0L
        waterfallAccMs = 0L
        // Per-receiver settings: volume, squelch, zoom, waterfall window and
        // the spectrum strip. Applied before the first frame so the UI and the
        // server agree immediately.
        val settings = repository.loadSettings(receiver.urlHash)
        settingsRemember = settings.remember
        volume = settings.volume.coerceIn(0f, 1f)
        AudioControl.volume = if (muted) 0f else volume
        squelch = settings.squelch.coerceIn(-150, 0)
        squelchUserSet = true
        AudioControl.squelch = squelch
        waterfallMinDb = settings.waterfallMinDb.coerceIn(-120f, 0f)
        waterfallMaxDb = settings.waterfallMaxDb.coerceIn(-120f, 0f)
        if (waterfallMaxDb <= waterfallMinDb) {
            waterfallMinDb = -120f
            waterfallMaxDb = -20f
        }
        spectrumEnabled = settings.spectrumEnabled
        pendingView = if (settings.zoomCenterHz != null && settings.zoomSpanHz != null) {
            settings.zoomCenterHz to settings.zoomSpanHz
        } else null
        _localBookmarks.value = repository.loadBookmarks(receiver.urlHash)
        frequency = receiver.defaultFrequencyHz ?: frequency
        val defaultMode = receiver.defaultMode
        if (tuneTo != null) {
            // A marker tune wins over the receiver default: start on the exact
            // frequency/mode so the UI and the first stream agree.
            frequency = tuneTo.first
            if (tuneTo.second != mode) {
                filterBandwidthHz = FilterBandwidth.defaultFor(tuneTo.second)
                mode = tuneTo.second
            }
        } else if (defaultMode != null) {
            if (defaultMode != mode) {
                // A receiver default is a mode change: start from its filter default.
                filterBandwidthHz = FilterBandwidth.defaultFor(defaultMode)
            }
            mode = defaultMode
        }
        // Restore the filter only when it belongs to the mode we are starting on;
        // a mode change must not inherit the previous mode's bandwidth.
        val savedBandwidth = settings.bandwidthHz
        filterBandwidthHz = if (savedBandwidth != null && settings.bandwidthMode == mode.name) {
            FilterBandwidth.clamp(savedBandwidth)
        } else {
            FilterBandwidth.defaultFor(mode)
        }
        receiver.squelch?.let { applySquelch(it, userSet = true) }
        AudioControl.squelch = squelch
        vfoAFreq = frequency
        vfoAMode = mode
        vfoBFreq = frequency
        vfoBMode = mode
        activeVfo = 'A'
        waterfallRowCounter = 0
        pendingBand = null
        userStopped = false
        autoReconnectExhausted = false
        autoReconnectJob?.cancel()
        autoReconnectJob = null
        viewModelScope.launch { repository.setLastReceiver(receiver.urlHash) }
        connectTo()
    }

    fun openWithTuning(receiver: SdrReceiver, frequencyHz: Long, mode: DemodMode) {
        open(receiver, frequencyHz to mode)
    }

    fun setWaterfallHeight(fraction: Float) {
        val clamped = fraction.coerceIn(0.08f, 0.98f)
        waterfallFraction = clamped
        val hash = receiver?.urlHash
        if (hash != null) {
            viewModelScope.launch { repository.saveWaterfallFraction(hash, clamped) }
        }
    }

    private fun currentSettings(): ReceiverRepository.ReceiverSettings =
        ReceiverRepository.ReceiverSettings(
            volume = volume,
            squelch = squelch,
            zoomCenterHz = centerHz.takeIf { it > 0L },
            zoomSpanHz = spanHz.takeIf { it > 0L },
            waterfallMinDb = waterfallMinDb,
            waterfallMaxDb = waterfallMaxDb,
            spectrumEnabled = spectrumEnabled,
            bandwidthHz = filterBandwidthHz.takeIf { it > 0 },
            bandwidthMode = mode.name,
            remember = settingsRemember,
        )

    /** Persists the per-server settings (frequency/mode are saved by [tune]). */
    private fun persistSettings() {
        val hash = receiver?.urlHash ?: return
        val settings = currentSettings()
        viewModelScope.launch { repository.saveSettings(hash, settings) }
    }

    /**
     * Debounced persistence for continuous gestures (pan/zoom). Writing
     * SharedPreferences on every frame would waste disk I/O and battery, so the
     * last state is written once the gesture settles.
     */
    private fun persistSettingsSoon() {
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            delay(350)
            persistSettings()
        }
    }

    fun changeWaterfallLevels(minDb: Float, maxDb: Float) {
        val lo = minDb.coerceIn(-120f, 0f)
        var hi = maxDb.coerceIn(-120f, 0f)
        if (hi <= lo) hi = (lo + 10f).coerceAtMost(0f)
        waterfallMinDb = lo
        waterfallMaxDb = hi
        persistSettings()
    }

    fun setSpectrumStripEnabled(enabled: Boolean) {
        spectrumEnabled = enabled
        persistSettings()
    }

    fun setRememberSettings(remember: Boolean) {
        settingsRemember = remember
        persistSettings()
    }

    fun resetSavedSettings() {
        val hash = receiver?.urlHash ?: return
        viewModelScope.launch {
            repository.clearSettings(hash)
            settingsRemember = true
            waterfallMinDb = -120f
            waterfallMaxDb = -20f
            spectrumEnabled = true
            volume = 1f
            AudioControl.volume = if (muted) 0f else 1f
            squelch = -150
            AudioControl.squelch = -150
            filterBandwidthHz = FilterBandwidth.defaultFor(mode)
            pendingView = null
            if (waterfallFullSpanHz > 0L) {
                centerHz = waterfallFullStartHz + waterfallFullSpanHz / 2
                spanHz = waterfallFullSpanHz
            }
            persistSettings()
        }
    }

    /** Zoom out to the whole receiver band. */
    fun zoomFullOut() {
        if (waterfallFullSpanHz > 0L) {
            setView(waterfallFullStartHz + waterfallFullSpanHz / 2, waterfallFullSpanHz)
        }
    }

    /** Zoom all the way in on the current frequency (50 kHz window). */
    fun zoomFullIn() {
        val span = ZoomSpan.MIN_HZ
        val center = if (waterfallFullSpanHz > 0L) {
            frequency.coerceIn(waterfallFullStartHz + span / 2, waterfallFullStartHz + waterfallFullSpanHz - span / 2)
        } else {
            frequency
        }
        setView(center, span)
    }

    /** Reconnect to the current server without changing the tuning. */
    fun reconnect() {
        connectTo()
    }

    fun connectTo() {
        val target = receiver ?: return
        userStopped = false
        autoReconnectExhausted = false
        autoReconnectJob?.cancel()
        autoReconnectJob = null
        // Only one attempt at a time, and no frames from the previous receiver.
        connectJob?.cancel()
        collectionJob?.cancel()
        connectJob = viewModelScope.launch { connectWithRetry(target) }
    }

    /**
     * Connects with automatic recovery. Protocol fallback (Kiwi<->OpenWebRX)
     * is handled inside ConnectToReceiver; here we add exponential backoff
     * (2s, 4s, 8s, 16s for up to 3 retries) and surface a "Reconnecting…"
     * banner before giving up and showing the recovery card.
     */
    private suspend fun connectWithRetry(target: SdrReceiver) {
        var lastError: SdrConnectionException? = null
        var attempt = 0

        while (attempt < ReconnectPolicy.MAX_ATTEMPTS) {
            if (attempt > 0) {
                isReconnecting = true
                reconnectAttempt = attempt
                state = ConnectionState.CONNECTING
                delay(ReconnectPolicy.delaysMs[attempt - 1])
            }
            try {
                establish(target, resyncTuning = false)
                isReconnecting = false
                reconnectAttempt = 0
                state = ConnectionState.STREAMING
                repository.markOnline(target, true)
                return
            } catch (e: SdrConnectionException) {
                currentCoroutineContext().ensureActive()
                lastError = e
                val retryable = e.failure?.type in setOf(
                    com.globalsdr.domain.model.FailureType.TIMEOUT,
                    com.globalsdr.domain.model.FailureType.PROTOCOL_MISMATCH,
                )
                if (!retryable) {
                    presentFailure(e)
                    return
                }
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                presentFailure(SdrConnectionException(e.message ?: "Unable to connect"))
                return
            }
            attempt++
        }

        isReconnecting = false
        lastError?.let { presentFailure(it) } ?: run {
            error = exhaustionError(target, ReconnectPolicy.MAX_ATTEMPTS)
            state = ConnectionState.ERROR
        }
    }

    /**
     * Opens a connection, attaches audio and starts collecting its streams.
     * Shared by initial connects and mid-stream reconnects so both paths get
     * the same audio attach, collector setup and tuning resync.
     */
    private suspend fun establish(target: SdrReceiver, resyncTuning: Boolean): SdrConnection {
        // Open the new connection before dropping the old one: if the connect
        // fails the previous receiver stays audible instead of stranding the
        // user on silence. Audio is swapped only after the new connection is up.
        val previous = connection
        val conn = connect.connect(target)
        connection = conn
        _bookmarks.value = emptyList()
        target.squelch?.let { conn.setSquelch(it) }
        val displaced = if (target.protocol != com.globalsdr.domain.model.SdrProtocol.WEBSDR) {
            // Stops the pipeline still fed by the previous connection so its
            // frames cannot leak into the new stream's buffer.
            playback.attach(conn)
        } else {
            // WebSDR has no audio: drop the old pipeline/service instead of
            // leaving it draining a connection that is about to be replaced.
            playback.detach()
        }
        val stale = displaced ?: previous
        if (stale !== null && stale !== conn) {
            runCatching { stale.disconnect() }
        }
        collect(conn)
        if (resyncTuning) {
            // A dropped stream may have left the receiver on another frequency;
            // resend the current VFO so display and receiver agree again.
            val freq = frequency
            val currentMode = mode
            if (freq != conn.currentFrequency.value || currentMode != conn.demodMode.value) {
                viewModelScope.launch { runCatching { conn.tune(freq, currentMode, filterBandwidthHz) } }
            }
        }
        return conn
    }

    /**
     * Reconnects after a mid-stream failure with the same backoff as the
     * initial connect. Stops on a non-retryable error, a user stop or a
     * receiver switch, and shows the recovery card when retries run out.
     */
    private fun scheduleAutoReconnect() {
        val target = receiver ?: return
        if (autoReconnectJob?.isActive == true || autoReconnectExhausted) return
        autoReconnectJob = viewModelScope.launch {
            var attempt = 0
            while (attempt < ReconnectPolicy.MAX_ATTEMPTS) {
                if (userStopped || receiver !== target) {
                    isReconnecting = false
                    return@launch
                }
                attempt++
                isReconnecting = true
                reconnectAttempt = attempt
                state = ConnectionState.CONNECTING
                delay(ReconnectPolicy.delaysMs[attempt - 1])
                if (userStopped || receiver !== target) {
                    isReconnecting = false
                    return@launch
                }
                try {
                    establish(target, resyncTuning = true)
                    isReconnecting = false
                    reconnectAttempt = 0
                    state = ConnectionState.STREAMING
                    repository.markOnline(target, true)
                    return@launch
                } catch (e: SdrConnectionException) {
                    currentCoroutineContext().ensureActive()
                    val retryable = e.failure?.type in setOf(
                        com.globalsdr.domain.model.FailureType.TIMEOUT,
                        com.globalsdr.domain.model.FailureType.PROTOCOL_MISMATCH,
                    )
                    if (!retryable) {
                        isReconnecting = false
                        // The old connection is dead: drop the pipeline/service
                        // instead of showing "playing" with no audio.
                        playback.stop()
                        presentFailure(e)
                        return@launch
                    }
                } catch (e: Exception) {
                    currentCoroutineContext().ensureActive()
                    isReconnecting = false
                    presentFailure(SdrConnectionException(e.message ?: "Connection lost"))
                    return@launch
                }
            }
            isReconnecting = false
            reconnectAttempt = 0
            // Retries exhausted: the pipeline is still fed by a connection that
            // keeps erroring, so stop it instead of advertising playback.
            playback.stop()
            autoReconnectExhausted = true
            error = exhaustionError(target, ReconnectPolicy.MAX_ATTEMPTS)
            state = ConnectionState.ERROR
        }
    }

    /**
     * Builds the failure shown after retries run out. When other online
     * receivers exist the recovery card offers them instead of only a retry,
     * as required when the selected server is gone.
     */
    private suspend fun exhaustionError(target: SdrReceiver, attempts: Int): ReceiverError {
        val alts = runCatching { repository.nearestOnlineAlternatives(target) }.getOrDefault(emptyList())
        return if (alts.isNotEmpty()) {
            ReceiverError.Connect(com.globalsdr.domain.model.FailureType.OFFLINE, alts)
        } else {
            ReceiverError.Generic("Connection lost after $attempts attempts", attempts)
        }
    }

    private fun presentFailure(e: SdrConnectionException) {
        error = e.failure?.let {
            ReceiverError.Connect(it.type, it.alternatives)
        } ?: ReceiverError.Generic(e.message)
        alternatives = e.failure?.alternatives ?: emptyList()
        state = ConnectionState.ERROR
    }

    private fun collect(conn: SdrConnection) {
        collectionJob?.cancel()
        // connectionState is an infinite flow: every collector needs its own child
        // coroutine, otherwise one never-ending collect blocks all the others.
        collectionJob = viewModelScope.launch {
            launch {
                conn.connectionState.collect { st ->
                    state = st
                    if (st != ConnectionState.STREAMING) {
                        // Missing/stalled data must not leave a stale S-meter or
                        // peak reading on screen.
                        peakDb = -120f
                        sMeter = 0f
                        sMeterSmooth = 0f
                    }
                    if (st == ConnectionState.ERROR && !userStopped && !autoReconnectExhausted && receiver != null) {
                        scheduleAutoReconnect()
                    }
                    val hash = targetHash
                    if (st == ConnectionState.STREAMING && !restoreDone && hash != null) {
                        restoreDone = true
                        val targetReceiver = receiver
                        viewModelScope.launch {
                            val pending = pendingTuning
                            if (pending != null && targetReceiver === receiver) {
                                // An explicit marker tune wins over the restored tuning.
                                pendingTuning = null
                                val (pendingFreq, pendingMode) = pending
                                val pendingError = rangeError(pendingFreq)
                                if (pendingError != null) {
                                    frequencyError = pendingError
                                    frequency = connection?.currentFrequency?.value ?: frequency
                                    mode = connection?.demodMode?.value ?: mode
                                } else {
                                    frequencyError = null
                                    if (pendingMode != mode) {
                                        filterBandwidthHz = FilterBandwidth.defaultFor(pendingMode)
                                    }
                                    frequency = pendingFreq
                                    mode = pendingMode
                                    syncActiveVfo()
                                    connection?.tune(pendingFreq, pendingMode, filterBandwidthHz)
                                }
                                return@launch
                            }
                            val saved = receiver?.defaultFrequencyHz?.let { freq -> receiver?.defaultMode?.let { freq to it } }
                                ?: repository.loadTuning(hash)
                            if (saved != null) {
                                val err = rangeError(saved.first)
                                if (err != null) {
                                    // Don't retune the receiver to a frequency it
                                    // cannot reach; stay on its actual tuning and
                                    // tell the user why.
                                    frequencyError = err
                                    frequency = connection?.currentFrequency?.value ?: frequency
                                    mode = connection?.demodMode?.value ?: mode
                                } else {
                                    frequencyError = null
                                    val savedMode = saved.second
                                    if (savedMode != mode) {
                                        // Restoring a different mode resets the filter to its default.
                                        filterBandwidthHz = FilterBandwidth.defaultFor(savedMode)
                                    }
                                    frequency = saved.first
                                    mode = savedMode
                                    syncActiveVfo()
                                    connection?.tune(saved.first, savedMode, filterBandwidthHz)
                                }
                            }
                        }
                    }
                }
            }
            launch { conn.currentFrequency.collect {
                frequency = it; syncActiveVfo()
            } }
            val bookmarkFlow = (conn as? OpenWebRxConnection)?.bookmarks
            if (bookmarkFlow != null) {
                launch { bookmarkFlow.collect { _bookmarks.value = it } }
            }
            launch { conn.demodMode.collect { newMode ->
                    if (newMode != mode) {
                        // The server changed mode: reset the manual filter.
                        mode = newMode
                        filterBandwidthHz = FilterBandwidth.defaultFor(newMode)
                    } else {
                        mode = newMode
                    }
                    if (!squelchUserSet) {
                        // Off until the user or the receiver sets a level.
                        val default = -150
                        applySquelch(default)
                        connection?.setSquelch(default)
                    }
                    syncActiveVfo()
                } }
            launch { conn.reportedModes.collect { modes -> reportedModes = modes } }
            launch {
                conn.spectrumFrames.collect { frame ->
                    spectrumFrame = frame
                    val peak = frame.binsCentidB.maxOrNull() ?: return@collect
                    val db = peak / 100f
                    peakDb = db
                    // Smooth the S-meter so single FFT frames do not flicker;
                    // peakDb remains the raw peak for the peak-hold display.
                    val target = if (db <= -119f) 0f else ((db + 120f) / 120f).coerceIn(0f, 1f)
                    sMeterSmooth += (target - sMeterSmooth) * 0.35f
                    sMeter = sMeterSmooth
                }
            }
            launch {
                conn.waterfallFrames.collect { frame ->
                    val row = frame.bins.copyOf()
                    val now = System.currentTimeMillis()
                    val previous = lastWaterfallRow
                    val previousTime = lastWaterfallTime
                    lastWaterfallRow = row
                    lastWaterfallTime = now

                    // Without a signed spectrum stream the newest waterfall row
                    // still gives a usable signal-strength estimate.
                    if (spectrumFrame == null) {
                        val maxBin = (row.maxOrNull()?.toInt() ?: 0) and 0xff
                        val db = if (frame.binsAreDb) WaterfallPalette.byteToDb(maxBin)
                        else maxBin / 255f * -120f
                        peakDb = db
                        sMeter = ((db + 120f) / 120f).coerceIn(0f, 1f)
                    }

                    // Waterfall speed is a display cadence: slow settings drop
                    // incoming rows instead of blending them into the scroll.
                    val stride = when {
                        waterfallSpeed <= 0.34f -> 4
                        waterfallSpeed <= 0.67f -> 2
                        else -> 1
                    }
                    val accept = stride == 1 || waterfallRowCounter++ % stride == 0
                    if (accept) {
                        waterfallRows.add(0, row)
                        waterfallTimes.add(0, now)
                        if (previous != null) {
                            waterfallAccMs += (now - previousTime).coerceAtLeast(0L)
                            val slots = (waterfallAccMs / WATERFALL_INTERVAL_MS).toInt()
                            waterfallAccMs -= slots * WATERFALL_INTERVAL_MS
                            val blends = (slots - 1).coerceIn(0, 8)
                            for (i in 1..blends) {
                                val f = i.toFloat() / (blends + 1)
                                waterfallRows.add(i, blendWaterfallRows(previous, row, f))
                                waterfallTimes.add(i, previousTime + ((now - previousTime) * f).toLong())
                            }
                        }
                        waterfallVersion++
                        while (waterfallRows.size > 1200) {
                            waterfallRows.removeAt(waterfallRows.lastIndex)
                            waterfallTimes.removeAt(waterfallTimes.lastIndex)
                        }
                    }

                    val fullStart = frame.frequencyStartHz
                    val fullSpan = frame.frequencySpanHz
                    if (fullSpan > 0L) {
                        val fullChanged = fullStart != waterfallFullStartHz || fullSpan != waterfallFullSpanHz
                        waterfallFullStartHz = fullStart
                        waterfallFullSpanHz = fullSpan
                        if (!displayInitialized || fullChanged) {
                                val preset = pendingBand
                                val saved = pendingView
                                if (!displayInitialized && preset != null) {
                                    centerHz = preset.centerHz
                                    spanHz = preset.spanHz.coerceAtMost(fullSpan)
                                    pendingBand = null
                                } else if (!displayInitialized && saved != null) {
                                    // Restore the per-server zoom on the first frame.
                                    setView(saved.first, saved.second)
                                    pendingView = null
                                } else {
                                    // First frame for this receiver (or a new full band):
                                    // show the whole band, then keep the user's zoom/pan.
                                    centerHz = fullStart + fullSpan / 2
                                    spanHz = fullSpan
                                }
                                displayInitialized = true
                            }
                    }
                    waterfallBinsAreDb = frame.binsAreDb
                }
            }
            launch { conn.audioStream.collect { } }
        }
    }

    private fun rangeError(frequencyHz: Long): ReceiverError.OutOfRange? {
        // Only the server-reported tunable range is authoritative. Before the
        // connection reports it, the current waterfall span is just the display
        // width and must not block a tune: the receiver can retune to it.
        val range = connection?.tunableRangeHz ?: return null
        if (frequencyHz < range.start || frequencyHz > range.endInclusive) {
            return ReceiverError.OutOfRange(frequencyHz, range.start, range.endInclusive)
        }
        return null
    }

    fun tune(newFrequency: Long, newMode: DemodMode) {
        rangeError(newFrequency)?.let {
            frequencyError = it
            return
        }
        frequencyError = null
        val modeChanged = newMode != mode
        frequency = newFrequency
        mode = newMode
        if (modeChanged) {
            // A new reception mode resets the manual filter to its default.
            filterBandwidthHz = FilterBandwidth.defaultFor(newMode)
            bandwidthJob?.cancel()
            bandwidthJob = null
            pendingBandwidthHz = null
            persistSettings()
        }
        syncActiveVfo()
        val hash = receiver?.urlHash
        viewModelScope.launch {
            if (hash != null) repository.saveTuning(hash, newFrequency, newMode)
            if (connection == null || state != ConnectionState.STREAMING) {
                // Not connected (or the stream dropped): remember the tuning
                // and reconnect so it actually takes effect instead of leaving
                // the user on a frequency the receiver never reached.
                restoreDone = false
                if (!userStopped) connectTo()
                return@launch
            }
            connection?.tune(newFrequency, newMode, filterBandwidthHz)
        }
    }

    fun switchVfo() {
        val target = if (activeVfo == 'A') 'B' else 'A'
        val targetFrequency = if (target == 'A') vfoAFreq else vfoBFreq
        val targetMode = if (target == 'A') vfoAMode else vfoBMode
        activeVfo = target
        frequency = targetFrequency
        mode = targetMode
        viewModelScope.launch {
            receiver?.urlHash?.let { repository.saveTuning(it, targetFrequency, targetMode) }
            connection?.tune(targetFrequency, targetMode, filterBandwidthHz)
        }
    }

    fun setStep(hz: Long) {
        stepHz = hz.coerceIn(1L, 1_000_000L)
    }

    fun nudge(deltaHz: Long) {
        val range = connection?.tunableRangeHz
        val target = range?.let { (frequency + deltaHz).coerceIn(it.start, it.endInclusive) }
            ?: (frequency + deltaHz)
        tune(target, mode)
    }

    private var knobJob: Job? = null
    private var pendingKnob: Long? = null
    private var lastKnobTuneAt = 0L

    /** Coalesced knob tuning; the final value is sent by [finishKnob]. */
    fun tuneKnob(newFrequency: Long) {
        frequency = newFrequency
        syncActiveVfo()
        val now = System.currentTimeMillis()
        if (now - lastKnobTuneAt >= 50L) {
            lastKnobTuneAt = now
            pendingKnob = null
            knobJob?.cancel()
            knobJob = null
            val target = newFrequency
            knobJob = viewModelScope.launch { connection?.tune(target, mode, filterBandwidthHz) }
        } else {
            pendingKnob = newFrequency
            knobJob?.cancel()
            knobJob = viewModelScope.launch {
                delay((50L - (now - lastKnobTuneAt)).coerceAtLeast(0L))
                val target = pendingKnob ?: return@launch
                pendingKnob = null
                lastKnobTuneAt = System.currentTimeMillis()
                connection?.tune(target, mode, filterBandwidthHz)
            }
        }
    }

    fun finishKnob() {
        val target = pendingKnob ?: return
        pendingKnob = null
        knobJob?.cancel()
        knobJob = null
        lastKnobTuneAt = System.currentTimeMillis()
        viewModelScope.launch {
            connection?.tune(target, mode, filterBandwidthHz)
            receiver?.urlHash?.let { repository.saveTuning(it, target, mode) }
        }
    }

    fun updateWaterfallSpeed(speed: Float) {
        waterfallSpeed = speed.coerceIn(0.25f, 2f)
    }

    fun updateWaterfallContrast(contrast: Float) {
        waterfallContrast = contrast.coerceIn(0.5f, 2f)
    }

    fun changeNotch(enabled: Boolean) {
        notch = enabled
        AudioControl.notch = enabled
    }

    fun selectBand(preset: BandPreset) {
        val error = rangeError(preset.centerHz)
        if (error != null) {
            frequencyError = error
            return
        }
        frequencyError = null
        if (!displayInitialized) pendingBand = preset
        if (preset.id == "fm-95" || preset.id == "fm-98") {
            mode = DemodMode.FM
            filterBandwidthHz = 200_000
        }
        setView(preset.centerHz, preset.spanHz)
        frequency = preset.centerHz
        val hash = receiver?.urlHash
        viewModelScope.launch {
            hash?.let { repository.saveTuning(it, preset.centerHz, mode) }
            connection?.tune(preset.centerHz, mode, filterBandwidthHz)
        }
        syncActiveVfo()
    }

    fun setView(center: Long, span: Long) {
        val maxSpan = waterfallFullSpanHz
        val safeSpan = if (maxSpan > 0L) span.coerceIn(ZoomSpan.MIN_HZ, maxSpan)
        else span.coerceIn(ZoomSpan.MIN_HZ, ZoomSpan.MAX_HZ)
        spanHz = safeSpan
        centerHz = if (maxSpan > 0L) {
            val minC = waterfallFullStartHz + safeSpan / 2
            val maxC = waterfallFullStartHz + maxSpan - safeSpan / 2
            center.coerceIn(minC, maxC)
        } else {
            center
        }
    }

    private fun syncActiveVfo() {
        if (activeVfo == 'A') {
            vfoAFreq = frequency
            vfoAMode = mode
        } else {
            vfoBFreq = frequency
            vfoBMode = mode
        }
    }

    fun selectMode(newMode: DemodMode) {
        tune(frequency, newMode)
    }

    fun setFilterBandwidth(hz: Int) {
        val clamped = FilterBandwidth.clamp(hz)
        if (clamped == filterBandwidthHz) return
        filterBandwidthHz = clamped
        pendingBandwidthHz = clamped
        // Coalesce drag events; the final value is sent on gesture end.
        persistSettingsSoon()
        bandwidthJob?.cancel()
        bandwidthJob = viewModelScope.launch {
            delay(50)
            val value = pendingBandwidthHz ?: return@launch
            connection?.tune(frequency, mode, value)
        }
    }

    fun endFilterBandwidthDrag() {
        bandwidthJob?.cancel()
        bandwidthJob = null
        val value = pendingBandwidthHz ?: return
        pendingBandwidthHz = null
        viewModelScope.launch {
            connection?.tune(frequency, mode, value)
        }
        persistSettings()
    }

    fun resetFilterBandwidth() {
        bandwidthJob?.cancel()
        bandwidthJob = null
        pendingBandwidthHz = null
        filterBandwidthHz = FilterBandwidth.defaultFor(mode)
        persistSettings()
        viewModelScope.launch {
            connection?.tune(frequency, mode, filterBandwidthHz)
        }
    }

    fun changeVolume(value: Float) {
        volume = value.coerceIn(0f, 1f)
        AudioControl.volume = if (muted) 0f else volume
        persistSettings()
    }

    fun setMutedEnabled(value: Boolean) {
        muted = value
        AudioControl.volume = if (value) 0f else volume
        persistSettings()
    }

    fun changeSquelch(level: Int) {
        applySquelch(level, userSet = true)
        connection?.setSquelch(level)
        persistSettings()
    }

    fun changeNoiseReduction(value: Int) {
        noiseReduction = value.coerceIn(0, 100)
        AudioControl.noiseReduction = noiseReduction
    }

    fun changeNoiseBlanker(enabled: Boolean) {
        noiseBlanker = enabled
        AudioControl.noiseBlanker = enabled
    }

    fun changeAttenuation(value: Int) {
        attenuation = value.coerceIn(0, 100)
        AudioControl.attenuation = attenuation
    }

    fun changeGain(value: Float) {
        gain = value.coerceIn(0.5f, 2f)
        AudioControl.gain = gain
        AudioControl.agc = false
        gainMode = GainMode.MANUAL
    }

    fun changeGainMode(mode: GainMode) {
        gainMode = mode
        AudioControl.agc = mode == GainMode.AUTO
    }

    fun changeDisplayOffset(db: Float) {
        displayOffsetDb = db.coerceIn(-24f, 24f)
    }

    fun stop() {
        userStopped = true
        autoReconnectJob?.cancel()
        autoReconnectJob = null
        connectJob?.cancel()
        connectJob = null
        isReconnecting = false
        val conn = connection
        connection = null
        collectionJob?.cancel()
        collectionJob = null
        _bookmarks.value = emptyList()
        state = ConnectionState.DISCONNECTED
        viewModelScope.launch {
            conn?.let { runCatching { it.disconnect() } }
            playback.stop()
        }
    }

    fun retry() {
        error = null
        connectTo()
    }

    fun panTo(newCenter: Long) {
        centerHz = newCenter
    }

    /**
     * Drag tuning: update the display centre and receiver frequency together.
     * Sends are coalesced to avoid flooding the WebSocket; the final position
     * is sent by [finishPan] when the gesture ends.
     */
    private var lastTuneAt = 0L
    private var pendingTune: Long? = null
    private var tuneJob: Job? = null

    fun panAndTune(newCenter: Long) {
        centerHz = newCenter
        frequency = newCenter
        persistSettingsSoon()
        val now = System.currentTimeMillis()
        if (now - lastTuneAt >= 50L) {
            lastTuneAt = now
            pendingTune = null
            tuneJob?.cancel()
            tuneJob = null
            val target = newCenter
            tuneJob = viewModelScope.launch { connection?.tune(target, mode, filterBandwidthHz) }
        } else {
            pendingTune = newCenter
            tuneJob?.cancel()
            tuneJob = viewModelScope.launch {
                delay((50L - (now - lastTuneAt)).coerceAtLeast(0L))
                val target = pendingTune ?: return@launch
                pendingTune = null
                lastTuneAt = System.currentTimeMillis()
                connection?.tune(target, mode, filterBandwidthHz)
            }
        }
    }

    fun finishPan() {
        val target = pendingTune ?: return
        pendingTune = null
        tuneJob?.cancel()
        tuneJob = null
        lastTuneAt = System.currentTimeMillis()
        tuneJob = viewModelScope.launch { connection?.tune(target, mode, filterBandwidthHz) }
    }

    // Marker dragging: moves the tuned frequency without changing the display
    // centre (offset tuning), coalesced like panAndTune so the receiver socket
    // is not flooded. Sends the final position on finishDragTune().
    private var lastDragTuneAt = 0L
    private var pendingDragTune: Long? = null
    private var dragTuneJob: Job? = null

    fun dragTo(newFrequency: Long) {
        val range = connection?.tunableRangeHz
        val target = range?.let { newFrequency.coerceIn(it.start, it.endInclusive) } ?: newFrequency
        frequency = target
        val now = System.currentTimeMillis()
        if (now - lastDragTuneAt >= 50L) {
            lastDragTuneAt = now
            pendingDragTune = null
            dragTuneJob?.cancel()
            dragTuneJob = null
            val t = target
            dragTuneJob = viewModelScope.launch { connection?.tune(t, mode, filterBandwidthHz) }
        } else {
            pendingDragTune = target
            dragTuneJob?.cancel()
            dragTuneJob = viewModelScope.launch {
                delay((50L - (now - lastDragTuneAt)).coerceAtLeast(0L))
                val t = pendingDragTune ?: return@launch
                pendingDragTune = null
                lastDragTuneAt = System.currentTimeMillis()
                connection?.tune(t, mode, filterBandwidthHz)
            }
        }
    }

    fun finishDragTune() {
        val target = pendingDragTune
        pendingDragTune = null
        dragTuneJob?.cancel()
        dragTuneJob = null
        if (target == null) return
        lastDragTuneAt = System.currentTimeMillis()
        viewModelScope.launch {
            connection?.tune(target, mode, filterBandwidthHz)
            receiver?.urlHash?.let { repository.saveTuning(it, target, mode) }
        }
    }

    fun zoom(factor: Float, anchorHz: Long? = null) {
        val oldSpan = spanHz
        val maxSpan = waterfallFullSpanHz
        // The receiver's own band is the limit once known (Kiwi: about 30 MHz).
        val clamped = ZoomSpan.next(oldSpan, factor, if (maxSpan > 0L) maxSpan else ZoomSpan.MAX_HZ)
        spanHz = clamped
        if (anchorHz != null) {
            var c = ZoomAnchor.keepAnchor(oldSpan, clamped, anchorHz, centerHz)
            if (maxSpan > 0L) {
                val minC = waterfallFullStartHz + clamped / 2
                val maxC = waterfallFullStartHz + maxSpan - clamped / 2
                c = c.coerceIn(minC, maxC)
            }
            centerHz = c
        }
        persistSettingsSoon()
    }

    fun strongestFrequency(): Long? {
        val row = waterfallRows.firstOrNull() ?: return null
        val fullStart = waterfallFullStartHz
        val fullSpan = waterfallFullSpanHz
        if (fullSpan <= 0L || row.size <= 1) {
            val best = WaterfallMapping.strongestBinIndex(row)
            val fraction = if (row.size <= 1) 0.5f else best.toFloat() / (row.size - 1)
            return centerHz + ((fraction - 0.5f) * spanHz).toLong()
        }
        val displayStart = centerHz - spanHz / 2
        val displayEnd = centerHz + spanHz / 2
        val binStart = ((displayStart - fullStart) * row.size / fullSpan)
            .toInt().coerceIn(0, row.size - 1)
        val binEnd = ((displayEnd - fullStart) * row.size / fullSpan)
            .toInt().coerceIn(0, row.size - 1)
        var best = binStart
        var bestValue = -1
        for (i in binStart..binEnd) {
            val v = row[i].toInt() and 0xff
            if (v > bestValue) {
                bestValue = v
                best = i
            }
        }
        val fraction = best.toFloat() / (row.size - 1)
        return fullStart + (fraction * fullSpan).toLong()
    }

    fun addFrequency(freq: Long, mode: DemodMode, label: String) {
        viewModelScope.launch { frequencies.addCustom(freq, mode, label) }
    }

    // ---- Local bookmarks (save / pick / rename / delete) --------------------

    private fun currentHash(): String? = receiver?.urlHash

    fun saveCurrentBookmark(label: String) {
        val hash = currentHash() ?: return
        val clean = label.trim().ifEmpty { "Bookmark ${_localBookmarks.value.size + 1}" }
        viewModelScope.launch {
            repository.addBookmark(hash, frequency, mode, clean)
            _localBookmarks.value = repository.loadBookmarks(hash)
        }
    }

    fun renameLocalBookmark(id: String, label: String) {
        val hash = currentHash() ?: return
        viewModelScope.launch {
            repository.renameBookmark(hash, id, label)
            _localBookmarks.value = repository.loadBookmarks(hash)
        }
    }

    fun deleteLocalBookmark(id: String) {
        val hash = currentHash() ?: return
        viewModelScope.launch {
            repository.deleteBookmark(hash, id)
            _localBookmarks.value = repository.loadBookmarks(hash)
        }
    }

    fun tuneBookmark(bookmark: ReceiverRepository.AppBookmark) {
        tune(bookmark.frequencyHz, bookmark.mode)
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}

private const val WATERFALL_INTERVAL_MS = 50L // 20 rows per second

private fun blendWaterfallRows(newer: ByteArray, older: ByteArray, f: Float): ByteArray {
    val n = minOf(newer.size, older.size)
    val out = ByteArray(n)
    for (i in 0 until n) {
        val a = newer[i].toInt() and 0xff
        val b = older[i].toInt() and 0xff
        out[i] = (a * (1f - f) + b * f).toInt().toByte()
    }
    return out
}
