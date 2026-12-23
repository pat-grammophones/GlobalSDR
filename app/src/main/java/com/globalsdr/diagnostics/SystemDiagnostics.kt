/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.globalsdr.BuildConfig
import com.globalsdr.i18n.AppLanguage
import com.globalsdr.i18n.StringKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Android entry point for the observational spectrum spike diagnostic.
 *
 * The journal itself is pure Kotlin (see SpikeDetector/SpikeJournal) so it can
 * be unit tested without an instrumented run. This class owns the bounded log
 * file and a snapshot the UI can render.
 */
object SystemDiagnostics {
    private const val TAG = "SpikeDiag"
    private const val LOG_NAME = "spectrum_diagnostics.log"
    private const val LOG_MAX_BYTES = 256 * 1024
    private const val MAX_SHARED_LOG_BYTES = 200L * 1024

    private var journal: SpikeJournal? = null
    private var logFile: File? = null

    private val _snapshot = MutableStateFlow(
        SpikeJournal.Snapshot(false, 0, 0, 0, 0, 0, 0, 0, 0, 0),
    )
    val snapshot: StateFlow<SpikeJournal.Snapshot> = _snapshot

    @Synchronized
    fun initialize(context: Context) {
        if (journal != null) return
        val file = File(context.filesDir, LOG_NAME)
        logFile = file
        val j = SpikeJournal(SpikeJournal.FileLogSink(file, LOG_MAX_BYTES))
        journal = j
        j.enable(BuildConfig.DEBUG)
        _snapshot.value = j.snapshot()
    }

    fun isEnabled(): Boolean = journal?.isEnabled() == true

    fun logPath(): String = logFile?.absolutePath ?: "-"


    fun setEnabled(enabled: Boolean) {
        val j = journal ?: return
        j.enable(enabled)
        _snapshot.value = j.snapshot()
    }

    fun submit(input: SpikeJournal.FrameInput) {
        val j = journal ?: return
        j.add(input)
        _snapshot.value = j.snapshot()
    }

    fun noteDrawn(frameNumber: Long, drawnDb: FloatArray?, drawnStartHz: Long, drawnSpanHz: Long) {
        val j = journal ?: return
        j.noteDrawn(frameNumber, drawnDb, drawnStartHz, drawnSpanHz)
        _snapshot.value = j.snapshot()
    }

    fun report(): String {
        val j = journal ?: return "Diagnostiek is nog niet gestart."
        val snap = j.snapshot()
        return j.buildReport() +
            "\n\nLogbestand: ${logFile?.absolutePath ?: "-"} (${snap.logBytes} bytes)\n" +
            "Ophalen op een debug-build: adb shell run-as com.globalsdr cat files/spectrum_diagnostics.log"
    }

    fun logText(): String {
        val file = logFile ?: return ""
        val previous = File(file.parentFile, file.name + ".previous")
        val raw = buildString {
            if (previous.exists()) appendLine(previous.readText().trimEnd())
            if (file.exists()) appendLine(file.readText().trimEnd())
        }
        if (raw.length <= MAX_SHARED_LOG_BYTES) return raw
        val start = raw.length - MAX_SHARED_LOG_BYTES.toInt()
        return raw.substring(start)
    }

    fun clear() {
        val j = journal ?: return
        j.clear()
        _snapshot.value = j.snapshot()
    }

    /**
     * One-time export: puts the report + log on the clipboard and writes a single
     * text file in the app private files dir. Returns the relative path so the
     * caller can show the matching adb pull command.
     */
    fun export(context: Context): String {
        val text = report() + "\n\n--- LOG ---\n" + logText()
        val strings = AppLanguage.strings(context)
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(strings[StringKey.DiagnosticsClipboard], text))
        val name = "GlobalSDR_diagnose_${System.currentTimeMillis()}.txt"
        File(context.filesDir, name).writeText(text)
        return "files/$name"
    }

    fun share(context: Context) {
        val text = report() + "\n\n--- LOG ---\n" + logText()
        val strings = AppLanguage.strings(context)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, strings[StringKey.Share]))
    }
}