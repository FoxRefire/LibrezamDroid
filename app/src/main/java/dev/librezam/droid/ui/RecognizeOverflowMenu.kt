package dev.librezam.droid.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.librezam.droid.R
import dev.librezam.droid.recognition.AutoRecognition
import dev.librezam.droid.recognition.FloatingButton

@Composable
fun RecognizeOverflowMenu(
    onOpenSettings: () -> Unit,
    onPickFile: () -> Unit,
    filePickEnabled: Boolean,
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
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

    androidx.compose.foundation.layout.Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.more_options),
                tint = LibrezamColors.Muted,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(min = 280.dp),
            containerColor = LibrezamColors.Surface,
        ) {
        OverflowActionRow(
            icon = Icons.Filled.Settings,
            label = stringResource(R.string.settings),
            onClick = {
                expanded = false
                onOpenSettings()
            },
        )
        HorizontalDivider(color = LibrezamColors.Surface2)
        OverflowToggleRow(
            icon = Icons.Filled.AutoAwesome,
            label = stringResource(R.string.auto_recognition),
            checked = automatic,
            onCheckedChange = { want ->
                automatic = if (!want) {
                    AutoRecognition.disable(context)
                    false
                } else {
                    enableAutomatic(context, automaticPermission::launch)
                }
            },
        )
        OverflowToggleRow(
            icon = Icons.Filled.Layers,
            label = stringResource(R.string.floating_button),
            checked = floating,
            onCheckedChange = { want ->
                floating = if (want) FloatingButton.enableOrAsk(context) else {
                    FloatingButton.disable(context)
                    false
                }
            },
        )
        HorizontalDivider(color = LibrezamColors.Surface2)
        OverflowActionRow(
            icon = Icons.Filled.AudioFile,
            label = stringResource(R.string.recognize_from_file),
            enabled = filePickEnabled,
            onClick = {
                expanded = false
                onPickFile()
            },
        )
        }
    }
}

@Composable
private fun OverflowActionRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        enabled = enabled,
        leadingIcon = {
            Icon(icon, contentDescription = null, tint = LibrezamColors.Text, modifier = Modifier.size(22.dp))
        },
        text = {
            Text(label, color = LibrezamColors.Text, fontSize = 15.sp)
        },
        onClick = onClick,
    )
}

@Composable
private fun OverflowToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    DropdownMenuItem(
        leadingIcon = {
            Icon(icon, contentDescription = null, tint = LibrezamColors.Text, modifier = Modifier.size(22.dp))
        },
        text = {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    color = LibrezamColors.Text,
                    fontSize = 15.sp,
                )
                BrandSwitch(checked = checked, onCheckedChange = onCheckedChange)
            }
        },
        onClick = { onCheckedChange(!checked) },
    )
}