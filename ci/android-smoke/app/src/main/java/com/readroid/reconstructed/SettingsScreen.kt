package com.readroid.reconstructed

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: LibraryRepository,
    darkTheme: Boolean,
    onDarkThemeChanged: (Boolean) -> Unit
) {
    val scope = rememberCoroutineScope()
    var sortOrder by remember { mutableStateOf(repository.getSortOrder()) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Definições", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        Text("Ordem padrão", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        Column {
            LibrarySortOrder.values().forEach { order ->
                RadioButton(
                    selected = sortOrder == order,
                    onClick = {
                        sortOrder = order
                        scope.launch { repository.saveSortOrder(order) }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(order.label)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text("Aparência", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        Switch(
            checked = darkTheme,
            onCheckedChange = onDarkThemeChanged,
            modifier = Modifier.align(Alignment.Start)
        )
        Text("Tema escuro")
    }
}
