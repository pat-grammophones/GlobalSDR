/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr

import android.content.Intent
import android.os.Handler
import android.os.Looper
import java.io.File
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.globalsdr.diagnostics.SystemDiagnostics
import com.globalsdr.data.receiver.ShareLinkParser
import com.globalsdr.domain.model.ReceiverUrl
import com.globalsdr.i18n.AppLanguage
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.Strings
import com.globalsdr.ui.GlobalSdrNavHost
import com.globalsdr.ui.theme.GlobalSdrTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val linkScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemDiagnostics.initialize(this)
        if (intent.getStringExtra("enable_diagnostics") == "1") {
            SystemDiagnostics.setEnabled(true)
        }
        if (intent.getStringExtra("dump_diagnostics") == "1") {
            val handler = Handler(Looper.getMainLooper())
            val writeDump = {
                val text = SystemDiagnostics.report() + "\n\n--- LOG ---\n" + SystemDiagnostics.logText()
                File(filesDir, "diagnostics_dump.txt").writeText(text)
                android.util.Log.d("DiagDump", "wrote files/diagnostics_dump.txt")
            }
            handler.post { writeDump() }
            handler.postDelayed({ writeDump() }, 30_000)
        }
        handleIntent(intent)
        enableEdgeToEdge()
        AppLanguage.init(this)
        setContent {
            val language by AppLanguage.state
            val strings = Strings.forLanguage(language)
            CompositionLocalProvider(LocalStrings provides strings) {
                val base = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(base.density, base.fontScale * 0.85f)) {
                    GlobalSdrTheme {
                        GlobalSdrNavHost()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        val raw = intent.data?.toString() ?: return
        val target = ShareLinkParser.parse(raw) ?: return
        val repo = ServiceLocator.receiverRepository
        linkScope.launch {
            val receiver = repo.addUserReceiver(
                name = target.host,
                host = target.host,
                port = target.port,
                protocol = target.protocol,
                scheme = target.scheme,
                frequencyHz = target.frequencyHz,
                mode = target.mode,
                squelch = target.squelch,
            )
            repo.setLastReceiver(receiver.urlHash)
        }
    }

    override fun onResume() {
        super.onResume()
        ServiceLocator.playbackEngine.onAppForeground()
    }

    override fun onPause() {
        ServiceLocator.playbackEngine.onAppBackground()
        super.onPause()
    }
}
