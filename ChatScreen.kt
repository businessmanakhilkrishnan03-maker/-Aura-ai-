package com.aura.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.assistant.AuraListenService
import com.aura.assistant.AuraViewModel
import com.aura.assistant.Mode
import com.aura.assistant.data.MessageEntity

@Composable
fun ChatScreen(vm: AuraViewModel, onMic: () -> Unit) {
    val msgs by vm.messages.collectAsState()
    val mode by vm.mode.collectAsState()
    val level by vm.level.collectAsState()
    val partial by vm.partial.collectAsState()
    val status by vm.status.collectAsState()
    val hasKey by vm.hasKey.collectAsState()
    val svcRunning by AuraListenService.running.collectAsState()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(msgs.size) {
        if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        // Microphone status — always visible
        val micText = when {
            mode == Mode.LISTENING -> "● Microphone ON — listening"
            svcRunning -> "● Microphone ON — wake-word service running"
            else -> "○ Microphone off"
        }
        Text(
            micText,
            color = if (mode == Mode.LISTENING || svcRunning) AuraColors.Blue else AuraColors.Muted,
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            textAlign = TextAlign.Center
        )

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            AuraOrb(mode, level, size = if (msgs.isEmpty()) 190.dp else 110.dp)
            Waveform(
                active = mode == Mode.LISTENING || mode == Mode.SPEAKING,
                level = if (mode == Mode.LISTENING) level else 0.4f,
                modifier = Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 48.dp)
            )
        }

        if (msgs.isEmpty()) {
            Text(
                if (hasKey) "Say or type something. Try: “Remind me in 10 minutes to stretch.”"
                else "Add your API key in Settings to wake AURA up.",
                color = AuraColors.Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp)
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(msgs, key = { it.id }) { Bubble(it) }
        }

        val line = when {
            partial.isNotBlank() -> "“$partial”"
            status.isNotBlank() -> status
            else -> ""
        }
        if (line.isNotEmpty()) {
            Text(
                line, color = AuraColors.Blue, fontSize = 13.sp,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Message AURA", color = AuraColors.Muted) },
                shape = RoundedCornerShape(24.dp),
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AuraColors.Blue,
                    unfocusedBorderColor = Color(0x33FFFFFF)
                )
            )
            IconButton(
                onClick = { vm.send(input); input = "" },
                enabled = input.isNotBlank() && mode != Mode.THINKING
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = AuraColors.Blue)
            }
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(AuraColors.Blue, AuraColors.Violet))),
                contentAlignment = Alignment.Center
            ) {
                IconButton(onClick = onMic) {
                    Icon(
                        if (mode == Mode.LISTENING) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (mode == Mode.LISTENING) "Stop listening" else "Start listening",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun Bubble(m: MessageEntity) {
    if (m.role == "tool") {
        Text(
            m.text, color = AuraColors.Muted, fontSize = 12.sp,
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
        )
        return
    }
    val user = m.role == "user"
    Box(Modifier.fillMaxWidth(), contentAlignment = if (user) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(
            Modifier
                .widthIn(max = 320.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    if (user) Brush.linearGradient(listOf(Color(0xFF0A6CFF), AuraColors.Violet))
                    else Brush.linearGradient(listOf(AuraColors.Surface, AuraColors.Surface))
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(m.text, color = AuraColors.Text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
