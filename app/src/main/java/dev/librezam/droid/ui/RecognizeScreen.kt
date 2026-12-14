package dev.librezam.droid.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import dev.librezam.core.Backends
import dev.librezam.core.HistorySort
import dev.librezam.core.SortField
import dev.librezam.core.Track
import dev.librezam.core.formatClip
import dev.librezam.core.sortHistory
import dev.librezam.core.visibleLinks
import dev.librezam.droid.R
import dev.librezam.droid.recognition.FailReason
import dev.librezam.droid.recognition.Phase
import dev.librezam.droid.recognition.RecognitionSource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun RecognizeScreen(onOpenSettings: () -> Unit, viewModel: RecognizeViewModel = viewModel()) {
    val context = LocalContext.current
    val data by viewModel.data.collectAsState()
    val phase by viewModel.phase.collectAsState()
    val sort by viewModel.sort.collectAsState()
    val history = remember(data.histories, sort) { sortHistory(data.histories, sort) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val mic = result[Manifest.permission.RECORD_AUDIO]
            ?: (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        if (mic) viewModel.listen() else viewModel.onPermissionDenied()
    }
    val pickAudio = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) viewModel.recognizeFile(uri)
    }
    val pickFile = {
        if (phase !is Phase.Listening) pickAudio.launch(arrayOf("audio/*"))
    }
    val listen = {
        val micGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        val prefs = context.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
        val askNotification = Build.VERSION.SDK_INT >= 33 &&
            !notificationsGranted &&
            !prefs.getBoolean(ASKED_NOTIFICATIONS, false)
        val missing = buildList {
            if (!micGranted) add(Manifest.permission.RECORD_AUDIO)
            if (askNotification) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isEmpty()) {
            viewModel.listen()
        } else {
            if (askNotification) prefs.edit().putBoolean(ASKED_NOTIFICATIONS, true).apply()
            permission.launch(missing.toTypedArray())
        }
    }
    val startFromOutside by viewModel.uiStart.collectAsState()
    LaunchedEffect(startFromOutside) {
        if (startFromOutside) {
            viewModel.consumeUiStart()
            listen()
        }
    }

    Box(Modifier.fillMaxSize().background(LibrezamColors.Bg)) {
        Image(
            painter = painterResource(R.drawable.bg_librezam),
            contentDescription = null,
            modifier = Modifier.fillMaxSize().blur(18.dp),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(LibrezamColors.Scrim))
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            item {
                Hero(
                    phase = phase,
                    selectedProviders = data.selectedProviders,
                    spotifyMode = data.spotifyOpenMode,
                    onListen = listen,
                    onPickFile = pickFile,
                    onOpenSettings = onOpenSettings,
                )
            }
            item {
                HistoryHeader(sort = sort, onSort = viewModel::toggleSort)
            }
            if (history.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.history_empty),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                        color = LibrezamColors.Faint,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                items(history, key = { "${it.timestamp}|${it.title}|${it.artist}" }) { track ->
                    HistoryCard(
                        track = track,
                        onOpen = { viewModel.show(track) },
                        onDelete = { viewModel.remove(track) },
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun Hero(
    phase: Phase,
    selectedProviders: List<String>,
    spotifyMode: String,
    onListen: () -> Unit,
    onPickFile: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val match = phase as? Phase.Match
    Box(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        if (match != null && match.track.art.isNotBlank()) {
            AsyncImage(
                model = match.track.art,
                contentDescription = null,
                modifier = Modifier.matchParentSize().blur(36.dp),
                contentScale = ContentScale.Crop,
                alpha = 0.7f,
            )
            Box(
                Modifier.matchParentSize().background(
                    Brush.verticalGradient(listOf(Color(0x590E1014), Color(0xE60E1014))),
                ),
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_librezam),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)),
                )
                Text(
                    "Librezam",
                    modifier = Modifier.padding(start = 8.dp).weight(1f),
                    color = LibrezamColors.Text,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings), tint = LibrezamColors.Muted)
                }
            }
            if (match == null) {
                ListenHero(phase = phase, onListen = onListen, onPickFile = onPickFile)
            } else {
                ResultHero(
                    track = match.track,
                    selectedProviders = selectedProviders,
                    spotifyMode = spotifyMode,
                    onListen = onListen,
                    onPickFile = onPickFile,
                )
            }
        }
    }
}

@Composable
private fun ListenHero(phase: Phase, onListen: () -> Unit, onPickFile: () -> Unit) {
    val listening = phase is Phase.Listening
    val listeningPhase = phase as? Phase.Listening
    val fromFile = listeningPhase?.source == RecognitionSource.File
    val transition = rememberInfiniteTransition(label = "listen")
    val breathe by transition.animateFloat(
        initialValue = 1f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(800, easing = EaseInOut), RepeatMode.Reverse),
        label = "breathe",
    )
    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_librezam),
            contentDescription = stringResource(R.string.listen),
            modifier = Modifier
                .size(168.dp)
                .graphicsLayer {
                    val scale = if (listening) breathe else 1f
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(22.dp, RoundedCornerShape(36.dp), ambientColor = LibrezamColors.Brand, spotColor = LibrezamColors.Brand)
                .clip(RoundedCornerShape(36.dp))
                .clickable(onClick = onListen),
        )
        if (listening && !fromFile) {
            Equalizer(Modifier.padding(top = 16.dp))
            AttemptBar(listeningPhase!!, Modifier.padding(top = 14.dp))
        }
        if (!listening) {
            TextButton(
                onClick = onPickFile,
                modifier = Modifier.padding(top = 10.dp),
            ) {
                Icon(
                    Icons.Filled.AudioFile,
                    contentDescription = null,
                    tint = LibrezamColors.BrandLight,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    stringResource(R.string.recognize_from_file),
                    modifier = Modifier.padding(start = 6.dp),
                    color = LibrezamColors.BrandLight,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        val message = statusMessage(phase)
        if (message.isNotEmpty()) {
            Text(
                message,
                modifier = Modifier.padding(top = if (listening) 12.dp else 18.dp),
                color = if (phase is Phase.Failed) LibrezamColors.Error else LibrezamColors.Text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
        }
        if (phase is Phase.Failed) {
            phase.detail?.takeIf { it.isNotBlank() }?.let { detail ->
                Text(
                    detail,
                    modifier = Modifier.padding(top = 4.dp, start = 12.dp, end = 12.dp),
                    color = LibrezamColors.Faint,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                stringResource(R.string.tap_to_retry),
                modifier = Modifier.padding(top = 4.dp),
                color = LibrezamColors.Muted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun statusMessage(phase: Phase): String = when (phase) {
    Phase.Idle -> ""
    is Phase.Listening -> {
        val backend = phase.backend
        when {
            backend != null -> stringResource(R.string.querying_with, Backends.label(backend))
            phase.source == RecognitionSource.File -> stringResource(R.string.recognizing_from_file)
            else -> stringResource(R.string.listening)
        }
    }
    is Phase.Failed -> when (phase.reason) {
        FailReason.Microphone -> stringResource(R.string.mic_failed)
        FailReason.Empty -> stringResource(R.string.no_audio_recorded)
        FailReason.Native -> stringResource(R.string.native_failed)
        FailReason.NotRecognized -> if (phase.source == RecognitionSource.File) {
            stringResource(R.string.song_not_recognized_from_file)
        } else {
            stringResource(R.string.song_not_recognized)
        }
        FailReason.FileRead -> stringResource(R.string.file_read_failed)
        FailReason.FileEmpty -> stringResource(R.string.file_empty)
    }
    is Phase.Match -> ""
}

@Composable
private fun Equalizer(modifier: Modifier = Modifier) {
    val durations = listOf(780, 1050, 660, 920, 700, 1120, 840)
    val transition = rememberInfiniteTransition(label = "eq")
    Row(modifier.height(22.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        durations.forEachIndexed { index, duration ->
            val height by transition.animateFloat(
                initialValue = 5f,
                targetValue = 22f,
                animationSpec = infiniteRepeatable(
                    animation = tween(duration, easing = EaseInOut),
                    repeatMode = RepeatMode.Reverse,
                    initialStartOffset = androidx.compose.animation.core.StartOffset(index * 90),
                ),
                label = "bar$index",
            )
            Box(
                Modifier
                    .width(4.dp)
                    .height(height.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(LibrezamColors.BrandLight),
            )
        }
    }
}

@Composable
private fun AttemptBar(phase: Phase.Listening, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        phase.rules.forEachIndexed { index, rule ->
            val previous = phase.rules.getOrNull(index - 1)?.durationMs ?: 0
            val span = (rule.durationMs - previous).coerceAtLeast(1)
            val filled = ((phase.elapsedMs - previous).coerceIn(0, span.toLong())).toFloat() / span
            Column(Modifier.weight(span.toFloat())) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0x33FFFFFF)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(filled.coerceIn(0f, 1f))
                            .height(3.dp)
                            .background(if (index == phase.activeIndex) LibrezamColors.BrandLight else LibrezamColors.Brand),
                    )
                }
                Text(
                    formatClip(rule.durationMs),
                    modifier = Modifier.padding(top = 4.dp).fillMaxWidth(),
                    color = if (index == phase.activeIndex) LibrezamColors.BrandLight else LibrezamColors.Faint,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun ResultHero(
    track: Track,
    selectedProviders: List<String>,
    spotifyMode: String,
    onListen: () -> Unit,
    onPickFile: () -> Unit,
) {
    val context = LocalContext.current
    val links = visibleLinks(track, selectedProviders)
    Column(
        Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(150.dp)
                .shadow(18.dp, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(LibrezamColors.Surface2),
            contentAlignment = Alignment.Center,
        ) {
            if (track.art.isBlank()) {
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = LibrezamColors.Faint, modifier = Modifier.size(48.dp))
            } else {
                AsyncImage(
                    model = track.art,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Text(
            track.title,
            modifier = Modifier.padding(top = 14.dp, start = 12.dp, end = 12.dp),
            color = LibrezamColors.Text,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        if (track.artist.isNotBlank()) {
            Text(track.artist, modifier = Modifier.padding(top = 3.dp), color = LibrezamColors.Text.copy(alpha = 0.85f), fontSize = 15.sp)
        }
        if (track.album.isNotBlank()) {
            Text(track.album, modifier = Modifier.padding(top = 2.dp), color = LibrezamColors.Muted, fontSize = 12.5.sp)
        }
        val clip = track.clipMs
        if (clip != null && track.backend.isNotBlank()) {
            Text(
                "${Backends.label(track.backend)} · ${formatClip(clip)}",
                modifier = Modifier.padding(top = 4.dp),
                color = LibrezamColors.Muted,
                fontSize = 12.sp,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                links.forEach { (provider, url) ->
                    Image(
                        painter = painterResource(providerIcon(provider.key)),
                        contentDescription = stringResource(R.string.search_on, provider.name),
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { openStreamingLink(context, provider.key, url, spotifyMode) },
                    )
                }
            }
            IconButton(
                onClick = onPickFile,
                modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(0x1FFFFFFF)),
            ) {
                Icon(Icons.Filled.AudioFile, contentDescription = stringResource(R.string.recognize_from_file), tint = LibrezamColors.Text)
            }
            IconButton(
                onClick = onListen,
                modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(0x1FFFFFFF)),
            ) {
                Icon(Icons.Filled.Replay, contentDescription = stringResource(R.string.listen_again), tint = LibrezamColors.Text)
            }
        }
    }
}

@Composable
private fun HistoryHeader(sort: HistorySort, onSort: (SortField) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.history), color = LibrezamColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        Spacer(Modifier.weight(1f))
        SortChip(stringResource(R.string.title), SortField.Title, sort) { onSort(SortField.Title) }
        SortChip(stringResource(R.string.artist), SortField.Artist, sort) { onSort(SortField.Artist) }
        SortChip(stringResource(R.string.date), SortField.Date, sort) { onSort(SortField.Date) }
    }
}

@Composable
private fun SortChip(label: String, field: SortField, sort: HistorySort, onClick: () -> Unit) {
    val active = sort.field == field
    val icon = when {
        !active -> Icons.Filled.UnfoldMore
        sort.ascending -> Icons.Filled.KeyboardArrowUp
        else -> Icons.Filled.KeyboardArrowDown
    }
    Row(
        Modifier
            .padding(start = 2.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) LibrezamColors.BrandSoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = if (active) LibrezamColors.BrandLight else LibrezamColors.Muted, fontSize = 12.sp)
        Icon(
            icon,
            contentDescription = null,
            tint = if (active) LibrezamColors.BrandLight else LibrezamColors.Muted,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun HistoryCard(track: Track, onOpen: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(7.dp)).background(LibrezamColors.Surface2),
            contentAlignment = Alignment.Center,
        ) {
            if (track.art.isBlank()) {
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = LibrezamColors.Faint, modifier = Modifier.size(18.dp))
            } else {
                AsyncImage(model = track.art, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Text(track.title, color = LibrezamColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = LibrezamColors.Muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (track.timestamp > 0L) {
            Text(formatHistoryDate(track.timestamp), color = LibrezamColors.Faint, fontSize = 11.sp)
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete), tint = LibrezamColors.Faint)
        }
    }
}

private const val UI_PREFS = "librezam_ui"
private const val ASKED_NOTIFICATIONS = "asked_post_notifications"

private fun formatHistoryDate(timestamp: Long): String {
    val date = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
    return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()).format(date)
}
