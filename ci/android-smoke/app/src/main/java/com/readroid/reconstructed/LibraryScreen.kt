package com.readroid.reconstructed

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.util.UUID

@Composable
fun LibraryScreen(
    repository: LibraryRepository,
    onItemSelected: (String) -> Unit,
    onItemEdit: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf(emptyList<LibraryItem>()) }
    var sortOrder by remember { mutableStateOf(repository.getSortOrder()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newAuthor by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var sortExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        items = repository.getSortedItems(sortOrder)
    }

    val filtered = items.filter {
        it.title.contains(query, ignoreCase = true) || it.author.contains(query, ignoreCase = true)
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Biblioteca", style = MaterialTheme.typography.headlineMedium)

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Pesquisar por título ou autor") },
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )

        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            OutlinedButton(onClick = { sortExpanded = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Ordenar por: " + sortOrder.label)
            }
            DropdownMenu(expanded = sortExpanded, onDismissRequest = { sortExpanded = false }) {
                LibrarySortOrder.values().forEach { order ->
                    DropdownMenuItem(
                        text = { Text(order.label) },
                        onClick = {
                            sortExpanded = false
                            sortOrder = order
                            scope.launch {
                                repository.saveSortOrder(order)
                                items = repository.getSortedItems(order)
                            }
                        }
                    )
                }
            }
        }

        Button(onClick = { showAddDialog = true }) {
            Text("Adicionar registo")
        }

        if (filtered.isEmpty()) {
            Text(if (query.isBlank()) "A biblioteca está vazia." else "Nenhum registo encontrado.")
        }
        LazyColumn(modifier = Modifier.weight(1f)) {
            items(filtered, key = { it.id }) { item ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            item.author.takeIf { it.isNotEmpty() } ?: "Sem autor",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    IconButton(onClick = {
                        onItemSelected(item.id)
                    }) {
                        Text("Detalhes", fontSize = 12.sp)
                    }
                    IconButton(onClick = {
                        scope.launch {
                            repository.removeItem(item.id)
                            items = repository.getSortedItems(sortOrder)
                        }
                    }) {
                        Text("✕", fontSize = 18.sp)
                    }
                    IconButton(onClick = {
                        scope.launch {
                            repository.toggleFavorite(item.id)
                            items = repository.getSortedItems(sortOrder)
                        }
                    }) {
                        Text(
                            text = if (item.isFavorite) "★" else "☆",
                            fontSize = 18.sp,
                            color = if (item.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = {
                        onItemEdit(item.id)
                    }) {
                        Text("✎", fontSize = 18.sp)
                    }
                }
                HorizontalDivider()
            }
        }

        Text(
            "Não implementado nesta tela: rastreio externo, downloads, sincronização com fontes e metadados online.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Adicionar registo") },
            text = {
                Column {
                    TextField(
                        value = newTitle,
                        onValueChange = { newTitle = it },
                        label = { Text("Título") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    TextField(
                        value = newAuthor,
                        onValueChange = { newAuthor = it },
                        label = { Text("Autor (opcional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newTitle.isNotBlank()) {
                            scope.launch {
                                repository.addItem(
                                        LibraryItem(
                                            id = UUID.randomUUID().toString(),
                                            title = newTitle.trim(),
                                            author = newAuthor.trim()
                                        )
                                )
                                items = repository.getSortedItems(sortOrder)
                            }
                            newTitle = ""
                            newAuthor = ""
                            showAddDialog = false
                        }
                    }
                ) { Text("Adicionar") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancelar") }
            }
        )
    }
}
