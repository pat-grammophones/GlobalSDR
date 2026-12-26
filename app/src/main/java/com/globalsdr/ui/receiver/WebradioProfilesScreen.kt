/*
 * Copyright (c) 2026 paddy brock. All rights reserved.
 */
package com.globalsdr.ui.receiver

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.globalsdr.data.webradio.ProfileSort
import com.globalsdr.data.webradio.WebradioProfile
import com.globalsdr.data.webradio.WebradioProfileStore
import com.globalsdr.data.webradio.profileBand
import com.globalsdr.data.webradio.filterProfiles
import com.globalsdr.data.webradio.sortProfiles
import com.globalsdr.domain.model.Band
import com.globalsdr.domain.model.DemodMode
import com.globalsdr.domain.model.FilterBandwidth
import com.globalsdr.ui.theme.DigitalText
import com.globalsdr.ui.theme.RadioAmber
import com.globalsdr.ui.theme.RadioAmberHot
import com.globalsdr.ui.theme.RadioBlue
import com.globalsdr.ui.theme.RadioBorder
import com.globalsdr.ui.theme.RadioRed
import com.globalsdr.ui.theme.RadioText
import com.globalsdr.ui.theme.RadioTextDim
import com.globalsdr.i18n.LocalStrings
import com.globalsdr.i18n.StringKey
import com.globalsdr.i18n.Strings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private val profileCategories = listOf(
    "Shortwave",
    "Medium Wave",
    "Longwave",
    "Amateur Radio",
    "International Broadcasting",
    "Utility",
    "HF Digital Modes",
)

private val profileModes = listOf(
    DemodMode.AM,
    DemodMode.NFM,
    DemodMode.WFM,
    DemodMode.FM,
    DemodMode.USB,
    DemodMode.LSB,
    DemodMode.CW,
    DemodMode.SAM,
    DemodMode.BCFM,
    DemodMode.DMR,
    DemodMode.DSTAR,
    DemodMode.P25,
    DemodMode.YSF,
    DemodMode.NXDN,
)

private fun formatProfileFrequency(hz: Long): String =
    if (hz >= 1_000_000L) String.format(Locale.US, "%.3f MHz", hz / 1_000_000.0)
    else String.format(Locale.US, "%.1f kHz", hz / 1000.0)

@Composable
fun WebradioProfilesSheet(
    viewModel: ReceiverViewModel,
    store: WebradioProfileStore,
    onClose: () -> Unit,
) {
    val strings = LocalStrings.current
    var refresh by remember { mutableIntStateOf(0) }
    val profiles = remember(refresh) { store.all() }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(strings[StringKey.All]) }
    var sort by remember { mutableStateOf(ProfileSort.NAME) }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<WebradioProfile?>(null) }
    var editorKey by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<WebradioProfile?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val visible = remember(profiles, query, category, sort) {
        sortProfiles(filterProfiles(profiles, query, category), sort)
    }
    val currentFreq = viewModel.frequency
    val currentMode = viewModel.mode
    val currentBandwidth = viewModel.filterBandwidthHz
    val active = remember(profiles, currentFreq, currentMode, currentBandwidth) {
        profiles.firstOrNull {
            it.frequencyHz == currentFreq &&
                it.mode == currentMode &&
                (it.bandwidthHz == null || it.bandwidthHz == currentBandwidth)
        }
    }
    val categories = remember(profiles) {
        (listOf(strings[StringKey.All]) + profiles.map { it.category }.distinct().sorted())
    }

    fun activate(profile: WebradioProfile) {
        viewModel.tune(profile.frequencyHz, profile.mode)
        profile.bandwidthHz?.let { viewModel.setFilterBandwidth(it) }
        scope.launch {
            delay(600)
            val ok = viewModel.frequency == profile.frequencyHz && viewModel.mode == profile.mode
            message = if (ok) {
                null
            } else {
                val error = viewModel.frequencyError
                if (error != null) {
                    strings[StringKey.OutOfRange].format(
                        error.frequencyHz / 1_000_000.0,
                        error.minHz / 1_000_000.0,
                        error.maxHz / 1_000_000.0,
                    )
                } else {
                    strings[StringKey.ProfileFrequencyInvalid]
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0E13))
                .systemBarsPadding()
                .navigationBarsPadding(),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = strings[StringKey.WebradioProfiles],
                        color = RadioAmber,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onClose) { Text(strings[StringKey.Close]) }
                }

                if (message != null) {
                    Text(
                        text = message.orEmpty(),
                        color = RadioRed,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    singleLine = true,
                    placeholder = { Text(strings[StringKey.ProfileSearchHint]) },
                    shape = RoundedCornerShape(12.dp),
                )

                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    categories.forEach { c ->
                        FilterChip(
                            selected = category == c,
                            onClick = { category = c },
                            label = { Text(c, fontSize = 11.sp) },
                        )
                    }
                }

                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (sort == ProfileSort.NAME) "Sorteer: naam" else "Sorteer: frequentie",
                        color = RadioTextDim,
                        fontSize = 11.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = {
                        sort = if (sort == ProfileSort.NAME) ProfileSort.FREQUENCY else ProfileSort.NAME
                    }) {
                        Text(if (sort == ProfileSort.NAME) "Naam" else "Frequentie", fontSize = 11.sp)
                    }
                }

                if (visible.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (query.isBlank() && category == strings[StringKey.All]) {
                                strings[StringKey.NoProfiles]
                            } else {
                                strings[StringKey.NoSearchResults]
                            },
                            color = RadioTextDim,
                            fontSize = 12.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(visible, key = { it.id }) { profile ->
                            ProfileCard(
                                profile = profile,
                                active = profile.id == active?.id,
                                onActivate = { activate(profile) },
                                onFavorite = {
                                    store.setFavorite(profile.id, !profile.favorite)
                                    refresh++
                                },
                                onEdit = {
                                    editing = profile
                                    editorKey = "edit-${profile.id}-${System.currentTimeMillis()}"
                                    showEditor = true
                                },
                                onDelete = { deleteTarget = profile },
                                activeLabel = strings[StringKey.ActiveProfile],
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        editing = null
                        editorKey = "new-${System.currentTimeMillis()}"
                        showEditor = true
                    },
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RadioBlue),
                ) {
                    Text(
                        text = strings[StringKey.AddProfile],
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }

    if (showEditor) {
        ProfileEditor(
            key = editorKey ?: "new",
            profile = editing,
            strings = strings,
            onDismiss = { showEditor = false },
            onSave = { saved ->
                val existing = editing
                val savedProfile = if (existing == null) store.add(saved) else store.update(existing.id) { saved.copy(id = it.id) }
                if (savedProfile != null) {
                    showEditor = false
                    refresh++
                }
            },
        )
    }

    deleteTarget?.let { profile ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(strings[StringKey.ProfileDeleteTitle], color = RadioText) },
            text = { Text(strings[StringKey.ProfileDeleteMessage].format(profile.name)) },
            confirmButton = {
                TextButton(onClick = {
                    store.delete(profile.id)
                    deleteTarget = null
                    refresh++
                }) { Text(strings[StringKey.Delete], color = RadioRed) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text(strings[StringKey.Cancel]) }
            },
        )
    }
}

@Composable
private fun ProfileCard(
    profile: WebradioProfile,
    active: Boolean,
    activeLabel: String,
    onActivate: () -> Unit,
    onFavorite: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val textColor = if (active) Color(0xFFFFD84D) else RadioText
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onActivate),
        shape = RoundedCornerShape(14.dp),
        color = if (active) RadioBlue else Color(0xFF151B25),
        border = BorderStroke(1.dp, if (active) Color(0xFFFFD84D) else RadioBorder),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.name,
                        color = textColor,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (active) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = activeLabel,
                            color = Color(0xFFFFD84D),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = formatProfileFrequency(profile.frequencyHz),
                    color = if (active) Color(0xFFFFD84D) else RadioAmberHot,
                    fontSize = 13.sp,
                    fontFamily = DigitalText.fontFamily,
                )
                Text(
                    text = "${profile.band} · ${profile.mode} · " + (
                        profile.bandwidthHz?.let { FilterBandwidth.format(it) }
                            ?: "standaard"
                        ),
                    color = RadioTextDim,
                    fontSize = 11.sp,
                )
                Text(profile.category, color = if (active) Color(0xFFFFD84D) else RadioBlue, fontSize = 10.sp)
                if (profile.description.isNotBlank()) {
                    Text(
                        text = profile.description,
                        color = RadioTextDim,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                TextButton(
                    onClick = onFavorite,
                    contentPadding = PaddingValues(2.dp),
                    modifier = Modifier.size(36.dp),
                ) {
                    Text(
                        text = if (profile.favorite) "★" else "☆",
                        color = if (profile.favorite) RadioAmber else RadioTextDim,
                        fontSize = 16.sp,
                    )
                }
                Row {
                    TextButton(
                        onClick = onEdit,
                        contentPadding = PaddingValues(2.dp),
                        modifier = Modifier.size(32.dp),
                    ) { Text("✎", color = RadioText, fontSize = 14.sp) }
                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(2.dp),
                        modifier = Modifier.size(32.dp),
                    ) { Text("✕", color = RadioRed, fontSize = 14.sp) }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileEditor(
    key: String,
    profile: WebradioProfile?,
    strings: Strings,
    onDismiss: () -> Unit,
    onSave: (WebradioProfile) -> Unit,
) {
    var name by remember(key) { mutableStateOf(profile?.name ?: "") }
    var freqText by remember(key) {
        mutableStateOf(
            profile?.frequencyHz?.let {
                if (it >= 1_000_000L) "%.3f".format(it / 1_000_000.0) else "%.1f".format(it / 1000.0)
            } ?: "",
        )
    }
    var mode by remember(key) { mutableStateOf(profile?.mode ?: DemodMode.AM) }
    var bwText by remember(key) { mutableStateOf(profile?.bandwidthHz?.toString() ?: "") }
    var category by remember(key) { mutableStateOf(profile?.category ?: "Shortwave") }
    var description by remember(key) { mutableStateOf(profile?.description ?: "") }
    var favorite by remember(key) { mutableStateOf(profile?.favorite ?: false) }
    var error by remember(key) { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize().background(Color(0xFF0B0E13)).systemBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.92f),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF151B25),
                border = BorderStroke(1.dp, RadioBorder),
            ) {
                Column(
                    Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = if (profile == null) strings[StringKey.AddProfile] else strings[StringKey.EditProfile],
                        color = RadioAmber,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(strings[StringKey.ProfileName]) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = freqText,
                        onValueChange = { freqText = it },
                        label = { Text(strings[StringKey.ProfileFrequency]) },
                        placeholder = { Text("95.000") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = error != null,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(strings[StringKey.ModeLabel], color = RadioTextDim, fontSize = 11.sp)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profileModes.forEach { m ->
                            FilterChip(
                                selected = mode == m,
                                onClick = { mode = m },
                                label = { Text(m.name, fontSize = 10.sp) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = bwText,
                        onValueChange = { bwText = it },
                        label = { Text(strings[StringKey.ProfileBandwidthLabel]) },
                        placeholder = { Text("standaard") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text(strings[StringKey.ProfileCategory]) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        profileCategories.forEach { c ->
                            FilterChip(
                                selected = category.equals(c, ignoreCase = true),
                                onClick = { category = c },
                                label = { Text(c, fontSize = 9.sp) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(strings[StringKey.Description]) },
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(strings[StringKey.Favorites], color = RadioText, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Switch(checked = favorite, onCheckedChange = { favorite = it })
                    }
                    if (error != null) {
                        Text(error.orEmpty(), color = RadioRed, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row {
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onDismiss) { Text(strings[StringKey.Cancel]) }
                        Button(
                            onClick = {
                                val hz = freqText.trim().replace(",", ".").toDoubleOrNull()
                                    ?.times(1_000_000.0)
                                    ?.toLong()
                                when {
                                    name.isBlank() -> error = strings[StringKey.ProfileNameRequired]
                                    hz == null || hz <= 0L || hz > 1_000_000_000L ->
                                        error = strings[StringKey.ProfileFrequencyInvalid]
                                    else -> {
                                        val bandwidth = bwText.trim().toIntOrNull()?.let {
                                            FilterBandwidth.clamp(it)
                                        }
                                        onSave(
                                            (profile ?: WebradioProfile(
                                                id = "new",
                                                name = "",
                                                frequencyHz = 0L,
                                                band = Band.HF,
                                                mode = DemodMode.AM,
                                                category = "Shortwave",
                                                source = "user",
                                            )).copy(
                                                name = name.trim(),
                                                frequencyHz = hz,
                                                band = profileBand(hz, mode),
                                                mode = mode,
                                                bandwidthHz = bandwidth,
                                                category = category.ifBlank { "Shortwave" },
                                                description = description.trim(),
                                                favorite = favorite,
                                            ),
                                        )
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RadioBlue),
                        ) {
                            Text(strings[StringKey.Save], color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}