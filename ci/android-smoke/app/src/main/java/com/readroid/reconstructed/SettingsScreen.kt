package com.readroid.reconstructed

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(repository: LibraryRepository) {
    var sortOrder by remember { mutableStateOf(repository.getSortOrder()) }
    var darkTheme by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Definições", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        Text("Ordem padrão", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        LibrarySortOrder.values().forEach { order ->
            RadioButton(
                selected = sortOrder == order,
                onClick = {
                    sortOrder = order
                    repository.saveSortOrder(order)
                }
            ) {
                Text(order.label)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text("Aparência", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))

        Switch(
            checked = darkTheme,
            onCheckedChange = { darkTheme = it },
            modifier = Modifier.align(Alignment.Start)
        ) {
            Text("Tema escuro")
        }
    }
}

private val LibrarySortOrder.label: String
    get() = when (this) {
        LibrarySortOrder.Title -> "Título"
        LibrarySortOrder.Author -> "Autor"
        LibrarySortOrder.AddedAt -> "Data de adição"
        LibrarySortOrder.Favorite -> "Favoritos"
    }
