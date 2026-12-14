package dev.librezam.droid.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.librezam.core.Backends
import dev.librezam.core.exportJson
import dev.librezam.core.BackupFormatException
import dev.librezam.core.FallbackRule
import dev.librezam.core.FallbackRules
import dev.librezam.core.LibrezamStore
import dev.librezam.core.StreamingCatalog
import dev.librezam.core.formatClip
import dev.librezam.core.historiesCsv
import dev.librezam.core.move
import dev.librezam.core.previewBackup
import dev.librezam.core.toggle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.librezam.droid.R
import dev.librezam.droid.recognition.AutoRecognition
import dev.librezam.droid.recognition.FloatingButton
import dev.librezam.droid.recognition.requestRecognizeTile
import java.time.Instant
import java.time.LocalDate
import java.util.Locale
import java.util.TimeZone

@Composable
fun SettingsMenuScreen(
    onBack: () -> Unit,
    onBackends: () -> Unit,
    onApi: () -> Unit,
    onStreaming: () -> Unit,
    onHistory: () -> Unit,
    onMisc: () -> Unit,
) {
    val context = LocalContext.current
    var floating by remember { mutableStateOf(FloatingButton.isOn(context)) }
    var automatic by remember { mutableStateOf(AutoRecognition.isOn(context)) }
    val automaticPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val askedMic = result.containsKey(Manifest.permission.RECORD_AUDIO)
        val micGranted = result[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED)
        if (askedMic && !micGranted) {
            automatic = false
            toast(context, context.getString(R.string.mic_failed))
            return@rememberLauncherForActivityResult
        }
        if (micGranted) {
            AutoRecognition.enable(context)
            automatic = true
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                FloatingButton.sync(context)
                floating = FloatingButton.isOn(context)
                AutoRecognition.sync(context)
                automatic = AutoRecognition.isOn(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    SettingsScaffold(stringResource(R.string.settings), onBack) {
        MenuRow(stringResource(R.string.backends_order), onBackends)
        MenuRow(stringResource(R.string.api_configuration), onApi)
        MenuRow(stringResource(R.string.streaming_providers), onStreaming)
        MenuRow(stringResource(R.string.history_management), onHistory)
        MenuRow(stringResource(R.string.miscellaneous), onMisc)
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    stringResource(R.string.auto_recognition),
                    color = LibrezamColors.Text,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
                Text(
                    stringResource(R.string.auto_recognition_description),
                    modifier = Modifier.padding(top = 4.dp),
                    color = LibrezamColors.Muted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
            BrandSwitch(checked = automatic, onCheckedChange = { want ->
                automatic = if (!want) {
                    AutoRecognition.disable(context)
                    false
                } else {
                    enableAutomatic(context, automaticPermission::launch)
                }
            })
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    stringResource(R.string.floating_button),
                    color = LibrezamColors.Text,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
                Text(
                    stringResource(R.string.floating_button_description),
                    modifier = Modifier.padding(top = 4.dp),
                    color = LibrezamColors.Muted,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                )
            }
            BrandSwitch(
                checked = floating,
                onCheckedChange = { want ->
                    floating = if (want) FloatingButton.enableOrAsk(context) else {
                        FloatingButton.disable(context)
                        false
                    }
                },
            )
        }
        Text(
            stringResource(R.string.qs_tile_add_description),
            modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
            color = LibrezamColors.Muted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
        PrimaryButton(stringResource(R.string.qs_tile_add)) {
            requestRecognizeTile(context)
        }
    }
}

@Composable
fun BackendSettingsScreen(store: LibrezamStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsState()
    SettingsScaffold(stringResource(R.string.backends), onBack) {
        Text(stringResource(R.string.recognition_rules), color = LibrezamColors.Text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            stringResource(R.string.recognition_rules_description),
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
            color = LibrezamColors.Muted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
        data.fallbackRules.forEachIndexed { index, rule ->
            key(rule.durationMs) {
                RuleCard(
                    index = index,
                    rule = rule,
                    onDuration = { ms ->
                        store.update { current ->
                            val taken = current.fallbackRules.mapIndexedNotNull { i, item ->
                                if (i == index) null else item.durationMs
                            }.toSet()
                            val duration = FallbackRules.unique(ms, taken)
                            current.copy(
                                fallbackRules = current.fallbackRules
                                    .mapIndexed { i, item -> if (i == index) item.copy(durationMs = duration) else item }
                                    .sortedBy { it.durationMs },
                            )
                        }
                    },
                    onToggle = { backend ->
                        val updated = rule.toggle(backend)
                        if (updated.backends == rule.backends && backend in rule.backends) {
                            toast(context, context.getString(R.string.need_one_backend))
                        } else {
                            store.update { current ->
                                current.copy(
                                    fallbackRules = current.fallbackRules.mapIndexed { i, item ->
                                        if (i == index) updated else item
                                    },
                                )
                            }
                        }
                    },
                    onMove = { backend, delta ->
                        store.update { current ->
                            current.copy(
                                fallbackRules = current.fallbackRules.mapIndexed { i, item ->
                                    if (i == index) item.move(backend, delta) else item
                                },
                            )
                        }
                    },
                    onDelete = {
                        if (data.fallbackRules.size <= 1) {
                            toast(context, context.getString(R.string.need_one_rule))
                        } else {
                            store.update { current ->
                                current.copy(fallbackRules = current.fallbackRules.filterIndexed { i, _ -> i != index })
                            }
                        }
                    },
                )
            }
        }
        PrimaryButton(stringResource(R.string.add_rule)) {
            store.update { current ->
                val duration = FallbackRules.suggestNew(current.fallbackRules.map { it.durationMs })
                current.copy(
                    fallbackRules = (current.fallbackRules + FallbackRule(duration, listOf("shazam")))
                        .sortedBy { it.durationMs },
                )
            }
        }
        Text(
            stringResource(R.string.recommended_settings),
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            color = LibrezamColors.Muted,
            fontSize = 13.sp,
        )
        PresetButton(stringResource(R.string.preset_shazam)) {
            store.update { it.copy(fallbackRules = FallbackRules.default) }
            toast(context, context.getString(R.string.preset_applied, context.getString(R.string.preset_shazam)))
        }
        PresetButton(stringResource(R.string.preset_accuracy)) {
            store.update { it.copy(fallbackRules = FallbackRules.accuracy) }
            toast(context, context.getString(R.string.preset_applied, context.getString(R.string.preset_accuracy)))
        }
    }
}

@Composable
private fun RuleCard(
    index: Int,
    rule: FallbackRule,
    onDuration: (Int) -> Unit,
    onToggle: (String) -> Unit,
    onMove: (String, Int) -> Unit,
    onDelete: () -> Unit,
) {
    var dragging by remember(rule.durationMs) { mutableFloatStateOf(rule.durationMs.toFloat()) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(LibrezamColors.Surface)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${stringResource(R.string.rule)} ${index + 1} · ${formatClip(dragging.toInt())}",
                modifier = Modifier.weight(1f),
                color = LibrezamColors.Text,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete_rule), tint = LibrezamColors.Danger)
            }
        }
        Slider(
            value = dragging,
            onValueChange = { dragging = it },
            onValueChangeFinished = { onDuration(dragging.toInt()) },
            valueRange = FallbackRules.MIN_MS.toFloat()..FallbackRules.MAX_MS.toFloat(),
            steps = ((FallbackRules.MAX_MS - FallbackRules.MIN_MS) / FallbackRules.STEP_MS) - 1,
            colors = SliderDefaults.colors(
                thumbColor = LibrezamColors.BrandLight,
                activeTrackColor = LibrezamColors.BrandLight,
                inactiveTrackColor = Color(0x33FFFFFF),
            ),
        )
        RuleBackends(rule, onToggle, onMove)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleBackends(rule: FallbackRule, onToggle: (String) -> Unit, onMove: (String, Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rule.backends.forEachIndexed { index, backend ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(LibrezamColors.BrandSoft)
                    .padding(start = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(Backends.label(backend), modifier = Modifier.weight(1f), color = LibrezamColors.BrandLight)
                IconButton(onClick = { onMove(backend, -1) }, enabled = index > 0) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.move_earlier), tint = LibrezamColors.Text)
                }
                IconButton(onClick = { onMove(backend, 1) }, enabled = index < rule.backends.lastIndex) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.move_later), tint = LibrezamColors.Text)
                }
                TextButton(onClick = { onToggle(backend) }) {
                    Text(stringResource(R.string.remove), color = LibrezamColors.Muted)
                }
            }
        }
        val available = Backends.all.filter { it !in rule.backends }
        if (available.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                available.forEach { backend ->
                    FilterChip(
                        selected = false,
                        onClick = { onToggle(backend) },
                        label = { Text(Backends.label(backend)) },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.padding(start = 4.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = LibrezamColors.Surface2,
                            labelColor = LibrezamColors.Text,
                            iconColor = LibrezamColors.Muted,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
fun ApiSettingsScreen(store: LibrezamStore, onBack: () -> Unit) {
    val data by store.data.collectAsState()
    val locale = Locale.getDefault()
    SettingsScaffold(stringResource(R.string.api_settings), onBack) {
        SectionTitle(stringResource(R.string.audd))
        SettingsField(
            label = stringResource(R.string.api_token),
            value = data.auddToken,
            secret = true,
            onValue = { value -> store.update { it.copy(auddToken = value) } },
        )
        SectionTitle(stringResource(R.string.acr_cloud))
        ModePicker(data.acrMode) { mode -> store.update { it.copy(acrMode = mode) } }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                store.update { it.copy(acrUseDefaultCredential = !it.acrUseDefaultCredential) }
            }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = data.acrUseDefaultCredential,
                onCheckedChange = { checked -> store.update { it.copy(acrUseDefaultCredential = checked) } },
                colors = CheckboxDefaults.colors(
                    checkedColor = LibrezamColors.BrandLight,
                    uncheckedColor = LibrezamColors.Muted,
                    checkmarkColor = Color.White,
                ),
            )
            Text(stringResource(R.string.use_default_credentials), color = LibrezamColors.Text)
        }
        if (data.acrUseDefaultCredential) {
            Text(
                stringResource(R.string.acr_no_bundled_credentials),
                modifier = Modifier.padding(bottom = 8.dp),
                color = LibrezamColors.Error,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
        }
        val acrEnabled = !data.acrUseDefaultCredential
        SettingsField(stringResource(R.string.host), data.acrHost, acrEnabled) { value ->
            store.update { it.copy(acrHost = value, acrUseDefaultCredential = false) }
        }
        SettingsField(stringResource(R.string.access_key), data.acrKey, acrEnabled, secret = true) { value ->
            store.update { it.copy(acrKey = value, acrUseDefaultCredential = false) }
        }
        SettingsField(stringResource(R.string.access_secret), data.acrSecret, acrEnabled, secret = true) { value ->
            store.update { it.copy(acrSecret = value, acrUseDefaultCredential = false) }
        }
        SectionTitle(stringResource(R.string.tencent))
        ModePicker(data.tencentMode) { mode -> store.update { it.copy(tencentMode = mode) } }
        SectionTitle(stringResource(R.string.netease))
        SettingsField(stringResource(R.string.netease_proxy), data.neteaseProxyUrl) { value ->
            store.update { it.copy(neteaseProxyUrl = value) }
        }
        Text(stringResource(R.string.netease_proxy_hint), color = LibrezamColors.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        SectionTitle(stringResource(R.string.shazam))
        SettingsField(
            stringResource(R.string.shazam_language),
            data.shazamLanguage,
            placeholder = locale.language.ifBlank { "en" },
        ) { value -> store.update { it.copy(shazamLanguage = value) } }
        SettingsField(
            stringResource(R.string.shazam_country),
            data.shazamCountry,
            placeholder = locale.country.ifBlank { "US" },
        ) { value -> store.update { it.copy(shazamCountry = value) } }
        SettingsField(
            stringResource(R.string.shazam_timezone),
            data.shazamTimezone,
            placeholder = TimeZone.getDefault().id,
        ) { value -> store.update { it.copy(shazamTimezone = value) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StreamingSettingsScreen(store: LibrezamStore, onBack: () -> Unit) {
    val context = LocalContext.current
    val data by store.data.collectAsState()
    val selected = StreamingCatalog.sanitize(data.selectedProviders)
    val available = StreamingCatalog.all.filter { it.key !in selected }
    SettingsScaffold(stringResource(R.string.providers), onBack) {
        SectionTitle(stringResource(R.string.select_providers))
        Text(
            stringResource(R.string.select_providers_description),
            color = LibrezamColors.Muted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
        Text(
            stringResource(R.string.selected_providers, selected.size),
            modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
            color = LibrezamColors.Text,
            fontWeight = FontWeight.Medium,
        )
        selected.forEachIndexed { index, key ->
            val provider = StreamingCatalog.byKey[key] ?: return@forEachIndexed
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(LibrezamColors.Surface2)
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(provider.name, modifier = Modifier.weight(1f), color = LibrezamColors.Text)
                IconButton(onClick = {
                    store.update { current -> current.copy(selectedProviders = moveKey(selected, key, -1)) }
                }, enabled = index > 0) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.move_earlier), tint = LibrezamColors.Text)
                }
                IconButton(onClick = {
                    store.update { current -> current.copy(selectedProviders = moveKey(selected, key, 1)) }
                }, enabled = index < selected.lastIndex) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.move_later), tint = LibrezamColors.Text)
                }
                TextButton(onClick = {
                    store.update { current -> current.copy(selectedProviders = selected.filterNot { it == key }) }
                }) {
                    Text(stringResource(R.string.remove), color = LibrezamColors.Muted)
                }
            }
        }
        Text(
            stringResource(R.string.available_providers),
            modifier = Modifier.padding(top = 10.dp, bottom = 8.dp),
            color = LibrezamColors.Text,
            fontWeight = FontWeight.Medium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            available.forEach { provider ->
                FilterChip(
                    selected = false,
                    onClick = {
                        if (selected.size >= StreamingCatalog.MAX) {
                            toast(context, context.getString(R.string.provider_limit))
                        } else {
                            store.update { it.copy(selectedProviders = selected + provider.key) }
                        }
                    },
                    label = { Text(provider.name) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = LibrezamColors.Surface,
                        labelColor = LibrezamColors.Text,
                    ),
                )
            }
        }
        SectionTitle(stringResource(R.string.open_spotify_in))
        ModeRow(stringResource(R.string.spotify_app), data.spotifyOpenMode == "app") {
            store.update { it.copy(spotifyOpenMode = "app") }
        }
        ModeRow(stringResource(R.string.spotify_browser), data.spotifyOpenMode == "browser") {
            store.update { it.copy(spotifyOpenMode = "browser") }
        }
        PrimaryButton(stringResource(R.string.reset_default)) {
            store.update { it.copy(selectedProviders = StreamingCatalog.defaultSelected, spotifyOpenMode = "app") }
        }
    }
}

@Composable
fun HistorySettingsScreen(store: LibrezamStore, onBack: () -> Unit) {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        writeText(context, uri, store.data.value.exportJson(Instant.now().toString()))
    }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        writeText(context, uri, historiesCsv(store.data.value.histories))
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = try {
            context.contentResolver.openInputStream(uri)?.use { it.bufferedReader().readText() }
        } catch (error: Exception) {
            toast(context, context.getString(R.string.import_failed, error.message ?: ""))
            null
        } ?: return@rememberLauncherForActivityResult
        try {
            previewBackup(text)
            pending = text
        } catch (_: BackupFormatException) {
            toast(context, context.getString(R.string.import_invalid))
        }
    }
    SettingsScaffold(stringResource(R.string.history), onBack) {
        Text(
            stringResource(R.string.import_note),
            modifier = Modifier.padding(bottom = 12.dp),
            color = LibrezamColors.Muted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
        PrimaryButton(stringResource(R.string.export_csv)) {
            exportCsv.launch("Librezam_histories.csv")
        }
        PrimaryButton(stringResource(R.string.export_json)) {
            exportJson.launch("Librezam_backup_${LocalDate.now()}.json")
        }
        PrimaryButton(stringResource(R.string.import_json)) {
            importJson.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
        PrimaryButton(stringResource(R.string.clear_histories)) {
            confirmClear = true
        }
    }
    val importText = pending
    if (importText != null) {
        val preview = try {
            previewBackup(importText)
        } catch (_: BackupFormatException) {
            null
        }
        if (preview != null) {
            ConfirmDialog(
                text = stringResource(R.string.confirm_overwrite, preview.exportedAt.ifBlank { "-" }, preview.historyCount),
                onConfirm = {
                    try {
                        store.importBackup(importText)
                        toast(context, context.getString(R.string.import_done))
                    } catch (error: Exception) {
                        toast(context, context.getString(R.string.import_failed, error.message ?: ""))
                    }
                    pending = null
                },
                onDismiss = { pending = null },
            )
        }
    }
    if (confirmClear) {
        ConfirmDialog(
            text = stringResource(R.string.confirm_clear),
            onConfirm = {
                store.update { it.copy(histories = emptyList()) }
                confirmClear = false
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
fun MiscSettingsScreen(store: LibrezamStore, onBack: () -> Unit) {
    val data by store.data.collectAsState()
    val languages = listOf(
        "auto" to R.string.language_auto,
        "en" to R.string.language_en,
        "ja" to R.string.language_ja,
        "de" to R.string.language_de,
        "fr" to R.string.language_fr,
        "ko" to R.string.language_ko,
        "ru" to R.string.language_ru,
        "zh_CN" to R.string.language_zh_cn,
        "zh_TW" to R.string.language_zh_tw,
        "es" to R.string.language_es,
        "it" to R.string.language_it,
    )
    SettingsScaffold(stringResource(R.string.miscellaneous), onBack) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.show_automatic_recognition_notifications),
                modifier = Modifier.weight(1f).padding(end = 12.dp),
                color = LibrezamColors.Text,
                fontSize = 15.sp,
                lineHeight = 20.sp,
            )
            BrandSwitch(
                checked = data.showAutomaticRecognitionNotifications,
                onCheckedChange = { enabled ->
                    store.update { it.copy(showAutomaticRecognitionNotifications = enabled) }
                },
            )
        }
        SectionTitle(stringResource(R.string.language))
        languages.forEach { (tag, label) ->
            ModeRow(stringResource(label), data.language == tag) {
                store.update { it.copy(language = tag) }
            }
        }
        Text(
            stringResource(R.string.import_note),
            modifier = Modifier.padding(top = 16.dp),
            color = LibrezamColors.Muted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
        )
    }
}

@Composable
internal fun BrandSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = LibrezamColors.Brand,
            uncheckedThumbColor = LibrezamColors.Muted,
            uncheckedTrackColor = LibrezamColors.Surface2,
            uncheckedBorderColor = LibrezamColors.Faint,
        ),
    )
}

internal fun enableAutomatic(
    context: Context,
    launch: (Array<String>) -> Unit,
): Boolean {
    val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    val prefs = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
    val askNotification = Build.VERSION.SDK_INT >= 33 &&
        !notificationsGranted &&
        !prefs.getBoolean(ASKED_NOTIFICATIONS, false)
    if (micGranted) {
        AutoRecognition.enable(context)
        if (askNotification) {
            prefs.edit().putBoolean(ASKED_NOTIFICATIONS, true).apply()
            launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
        return true
    }
    if (askNotification) prefs.edit().putBoolean(ASKED_NOTIFICATIONS, true).apply()
    val missing = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (askNotification) add(Manifest.permission.POST_NOTIFICATIONS)
    }
    launch(missing.toTypedArray())
    return false
}

@Composable
private fun ModePicker(selected: String, onSelect: (String) -> Unit) {
    listOf(
        "both" to R.string.both,
        "original" to R.string.original,
        "humming" to R.string.humming,
    ).forEach { (mode, label) ->
        ModeRow(stringResource(label), selected == mode) { onSelect(mode) }
    }
}

@Composable
private fun ModeRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = LibrezamColors.BrandLight, unselectedColor = LibrezamColors.Muted),
        )
        Text(label, color = LibrezamColors.Text)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        containerColor = LibrezamColors.Bg,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(title, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = Color(0xF20E1014),
                    titleContentColor = LibrezamColors.Text,
                    navigationIconContentColor = LibrezamColors.Text,
                ),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            content = content,
        )
    }
}

@Composable
private fun MenuRow(title: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(LibrezamColors.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, modifier = Modifier.weight(1f), color = LibrezamColors.Text)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = LibrezamColors.Faint)
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
        color = LibrezamColors.Text,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun SettingsField(
    label: String,
    value: String,
    enabled: Boolean = true,
    secret: Boolean = false,
    placeholder: String = "",
    onValue: (String) -> Unit,
) {
    var hidden by remember(secret) { mutableStateOf(secret) }
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        label = { Text(label) },
        placeholder = if (placeholder.isNotEmpty()) {
            { Text(placeholder) }
        } else {
            null
        },
        singleLine = true,
        visualTransformation = if (hidden) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (secret) {
            {
                IconButton(onClick = { hidden = !hidden }) {
                    Icon(
                        if (hidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = stringResource(if (hidden) R.string.show_secret else R.string.hide_secret),
                        tint = LibrezamColors.Muted,
                    )
                }
            }
        } else {
            null
        },
        colors = fieldColors(),
    )
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = LibrezamColors.Text,
    unfocusedTextColor = LibrezamColors.Text,
    disabledTextColor = LibrezamColors.Faint,
    focusedBorderColor = LibrezamColors.BrandLight,
    unfocusedBorderColor = Color(0x22FFFFFF),
    disabledBorderColor = Color(0x12FFFFFF),
    focusedLabelColor = LibrezamColors.BrandLight,
    unfocusedLabelColor = LibrezamColors.Muted,
    disabledLabelColor = LibrezamColors.Faint,
    cursorColor = LibrezamColors.BrandLight,
    focusedContainerColor = LibrezamColors.Surface,
    unfocusedContainerColor = LibrezamColors.Surface,
    disabledContainerColor = LibrezamColors.Surface,
    focusedPlaceholderColor = LibrezamColors.Faint,
    unfocusedPlaceholderColor = LibrezamColors.Faint,
)

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        colors = ButtonDefaults.buttonColors(containerColor = LibrezamColors.Brand, contentColor = Color.White),
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(text)
    }
}

@Composable
private fun PresetButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Text(text, color = LibrezamColors.BrandLight)
    }
}

@Composable
private fun ConfirmDialog(text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LibrezamColors.Surface2,
        textContentColor = LibrezamColors.Text,
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.yes), color = LibrezamColors.BrandLight) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.no), color = LibrezamColors.Muted) }
        },
    )
}

private fun moveKey(keys: List<String>, key: String, delta: Int): List<String> {
    val index = keys.indexOf(key)
    val next = index + delta
    if (index < 0 || next !in keys.indices) return keys
    val updated = keys.toMutableList()
    val item = updated.removeAt(index)
    updated.add(next, item)
    return updated
}

private fun writeText(context: Context, uri: android.net.Uri, text: String) {
    try {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(text.toByteArray(Charsets.UTF_8))
        } ?: error("Unable to open the destination")
    } catch (error: Exception) {
        toast(context, context.getString(R.string.export_failed, error.message ?: ""))
    }
}

internal fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

private const val UI_PREFS = "librezam_ui"
private const val ASKED_NOTIFICATIONS = "asked_post_notifications"
