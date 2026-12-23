/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import android.widget.Toast
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.globalsdr.diagnostics.SystemDiagnostics
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.StringKey
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiagnosticsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val snap by SystemDiagnostics.snapshot.collectAsState()
    var report by remember { mutableStateOf(SystemDiagnostics.report()) }

    LaunchedEffect(Unit) {
        while (true) {
            report = SystemDiagnostics.report()
            delay(1000)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings[StringKey.DiagnosticsTitle]) },
                navigationIcon = {
                    TextButton(onClick = onBack) { Text(strings[StringKey.Back]) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()),
        ) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text(strings[StringKey.Detection], modifier = Modifier.weight(1f))
                Switch(checked = snap.enabled, onCheckedChange = { checked ->
                    SystemDiagnostics.setEnabled(checked)
                    report = SystemDiagnostics.report()
                })
            }
            Text(
                strings[StringKey.Frames].format(snap.framesAnalyzed, snap.spectrumFrames, snap.waterfallFrames),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                strings[StringKey.InvalidPackets].format(snap.invalidInputs, snap.renderObserved, snap.renderMismatches),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                strings[StringKey.Episodes].format(snap.episodesClosed, snap.episodesOpen),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                text = strings[StringKey.LogFile].format(SystemDiagnostics.logPath(), snap.logBytes),
            )
            Text(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                text = strings[StringKey.CaptureHint],
            )
            var exported by remember { mutableStateOf<String?>(null) }
            Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                TextButton(onClick = { SystemDiagnostics.share(context) }) { Text(strings[StringKey.ShareLog]) }
                TextButton(onClick = {
                                    val path = SystemDiagnostics.export(context)
                                    exported = path
                                    Toast.makeText(
                                        context,
                                        strings[StringKey.CopiedToClipboard].format(path),
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }) { Text(strings[StringKey.SendToPc]) }
                TextButton(onClick = {
                    SystemDiagnostics.clear()
                    report = SystemDiagnostics.report()
                }) { Text(strings[StringKey.Clear]) }
            }
            exported?.let {
                Text(
                    strings[StringKey.PcCommand].format(it),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                strings[StringKey.ReadOnlyNote],
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(8.dp))
            Text(report, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(16.dp))
            Spacer(Modifier.height(24.dp))
        }
    }
}