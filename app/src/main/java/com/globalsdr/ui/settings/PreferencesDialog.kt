/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.globalsdr.i18n.AppLanguage
import com.globalsdr.i18n.StringKey
import com.globalsdr.i18n.Language
import com.globalsdr.i18n.LocalStrings

@Composable
fun PreferencesDialog(onDismiss: () -> Unit) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val language by AppLanguage.state

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings[StringKey.PreferencesTitle]) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(strings[StringKey.Language], style = MaterialTheme.typography.labelLarge)
                Text(
                    strings[StringKey.SelectLanguage],
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Language.entries.forEach { lang ->
                    val selected = lang == language
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { AppLanguage.set(context, lang) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = lang.nativeName,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        if (selected) {
                            Text("✓", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings[StringKey.Done]) }
        },
    )
}