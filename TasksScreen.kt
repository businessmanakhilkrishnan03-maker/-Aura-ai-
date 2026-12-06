package com.aura.assistant.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.assistant.AuraViewModel

@Composable
fun TasksScreen(vm: AuraViewModel) {
    val tasks by vm.tasks.collectAsState()
    var title by remember { mutableStateOf("") }
    val open = tasks.count { !it.done }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Task dashboard", fontSize = 24.sp, color = AuraColors.Text)
        Text("$open open · ${tasks.size - open} done", color = AuraColors.Blue, modifier = Modifier.padding(bottom = 12.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = title, onValueChange = { title = it }, singleLine = true,
                modifier = Modifier.weight(1f), placeholder = { Text("New task") }
            )
            IconButton(onClick = { vm.addTask(title); title = "" }, enabled = title.isNotBlank()) {
                Icon(Icons.Filled.Add, contentDescription = "Add task", tint = AuraColors.Blue)
            }
        }

        if (tasks.isEmpty()) {
            Text(
                "No tasks yet. Add one here, or ask AURA to create some.",
                color = AuraColors.Muted, modifier = Modifier.padding(top = 24.dp)
            )
        }

        LazyColumn(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tasks, key = { it.id }) { t ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(AuraColors.Surface)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = t.done, onCheckedChange = { vm.toggleTask(t) },
                        colors = CheckboxDefaults.colors(checkedColor = AuraColors.Violet, uncheckedColor = AuraColors.Muted)
                    )
                    Text(
                        t.title,
                        modifier = Modifier.weight(1f),
                        color = if (t.done) AuraColors.Muted else AuraColors.Text,
                        textDecoration = if (t.done) TextDecoration.LineThrough else null
                    )
                    IconButton(onClick = { vm.deleteTask(t) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete task", tint = AuraColors.Muted)
                    }
                }
            }
        }
    }
}
