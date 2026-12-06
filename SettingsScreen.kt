package com.aura.assistant.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.aura.assistant.AuraListenService
import com.aura.assistant.AuraNotificationListener
import com.aura.assistant.AuraViewModel

private fun Context.has(p: String) =
    ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

@Composable
private fun Section(title: String) {
    Text(title, color = AuraColors.Blue, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
}

@Composable
fun SettingsScreen(vm: AuraViewModel) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }

    val micGranted = remember(tick) { ctx.has(Manifest.permission.RECORD_AUDIO) }
    val notifGranted = remember(tick) {
        Build.VERSION.SDK_INT < 33 || ctx.has(Manifest.permission.POST_NOTIFICATIONS)
    }
    val listenerOn = remember(tick) {
        NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }

    val svc by AuraListenService.running.collectAsState()
    val hasKey by vm.hasKey.collectAsState()
    val memories by vm.memories.collectAsState()

    var key by remember { mutableStateOf("") }
    var model by remember { mutableStateOf(vm.prefs.model) }
    var wake by remember { mutableStateOf(vm.prefs.wakeWord) }
    var speak by remember { mutableStateOf(vm.prefs.speakReplies) }
    var cont by remember { mutableStateOf(vm.prefs.continuousVoice) }
    var confirmClear by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Settings & permissions", fontSize = 24.sp, color = AuraColors.Text)

        Section("AI connection")
        Text(
            if (hasKey) "API key is saved (encrypted on this device)." else "No API key saved.",
            color = AuraColors.Muted
        )
        OutlinedTextField(
            value = key, onValueChange = { key = it }, singleLine = true,
            label = { Text("Anthropic API key") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = model, onValueChange = { model = it; vm.saveModel(it) }, singleLine = true,
            label = { Text("Model") }, modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.saveKey(key); key = "" }, enabled = key.isNotBlank()) { Text("Save key") }
            OutlinedButton(onClick = { vm.testConnection() }, enabled = hasKey) { Text("Test connection") }
            if (hasKey) TextButton(onClick = { vm.saveKey("") }) { Text("Remove") }
        }
        Text(
            "Your conversation text is sent to the AI provider using your own key. The key is never inside the APK.",
            color = AuraColors.Muted, fontSize = 12.sp
        )

        Section("Voice")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Speak replies aloud", Modifier.weight(1f), color = AuraColors.Text)
            Switch(checked = speak, onCheckedChange = { speak = it; vm.prefs.speakReplies = it })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Keep listening after each spoken reply", Modifier.weight(1f), color = AuraColors.Text)
            Switch(checked = cont, onCheckedChange = { cont = it; vm.prefs.continuousVoice = it })
        }

        Section("Wake word (experimental)")
        OutlinedTextField(
            value = wake, onValueChange = { wake = it; vm.prefs.wakeWord = it }, singleLine = true,
            label = { Text("Wake phrase") }, modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Listen for wake word in background", Modifier.weight(1f), color = AuraColors.Text)
            Switch(checked = svc, onCheckedChange = { on ->
                if (on) {
                    if (!micGranted) {
                        micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else {
                        if (!notifGranted) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        ContextCompat.startForegroundService(ctx, Intent(ctx, AuraListenService::class.java))
                    }
                } else {
                    ctx.stopService(Intent(ctx, AuraListenService::class.java))
                }
            })
        }
        Text(
            "When on, a persistent notification shows and the microphone is in use. Android has no always-on hotword API for apps, " +
                "so this repeatedly runs the system speech recognizer: it uses noticeable battery, may be limited by your phone maker, " +
                "and the recognizer may send audio to its provider. AURA never stores audio. Turn it off any time here or from the notification.",
            color = AuraColors.Muted, fontSize = 12.sp
        )

        Section("Permissions")
        PermRow("Microphone", micGranted, "Grant") { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
        PermRow("Notifications (reminders, wake alert)", notifGranted, "Grant") {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        PermRow("Notification access (read other apps' notifications)", listenerOn, "Open settings") {
            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        if (listenerOn) {
            OutlinedButton(onClick = { AuraNotificationListener.clear() }) { Text("Clear captured notifications") }
        }
        Text(
            "Alarms, calendar, messages, maps and search hand off to your normal apps; AURA never sends messages or saves events by itself. " +
                "Reading notifications and saving memories always ask you first.",
            color = AuraColors.Muted, fontSize = 12.sp
        )

        Section("Memory")
        if (memories.isEmpty()) Text("Nothing remembered.", color = AuraColors.Muted)
        memories.forEachIndexed { i, m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m, Modifier.weight(1f), color = AuraColors.Text)
                TextButton(onClick = { vm.removeMemory(i) }) { Text("Forget") }
            }
        }

        Section("Privacy")
        OutlinedButton(onClick = { confirmClear = true }) { Text("Delete conversation history") }
        Text(
            "Background activity: only the optional wake-word service (visible notification) and scheduled reminders. Nothing else runs in the background.",
            color = AuraColors.Muted, fontSize = 12.sp
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all conversations?") },
            text = { Text("This cannot be undone. Tasks and memories are kept.") },
            confirmButton = { TextButton(onClick = { vm.clearHistory(); confirmClear = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PermRow(label: String, granted: Boolean, action: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = AuraColors.Text)
        if (granted) Text("On", color = AuraColors.Blue)
        else TextButton(onClick = onClick) { Text(action) }
    }
}
