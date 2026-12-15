package com.readroid.reconstructed

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ReconstructedApp(context = this@MainActivity)
        }
    }
}

private enum class AppTab(
    val label: String,
    val iconLabel: String
) {
    Library("Biblioteca", "📚"),
    Updates("Atualizações", "🔄"),
    History("Histórico", "🕒"),
    Browse("Navegar", "🔍"),
    More("Mais", "⋮")
}

@Composable
private fun ReconstructedApp(context: Context) {
    val repository = remember { LibraryRepository(context) }
    var selectedTab by remember { mutableStateOf(AppTab.Library) }
    var selectedItemId by remember { mutableStateOf<String?>(null) }
    var editingItemId by remember { mutableStateOf<String?>(null) }

    MaterialTheme {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    AppTab.values().forEach { tab ->
                        NavigationBarItem(
                            icon = { Text(tab.iconLabel, fontSize = 20.sp) },
                            label = { Text(tab.label) },
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab }
                        )
                    }
                }
            }
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                when (selectedTab) {
                    AppTab.Library -> LibraryScreen(
                        repository = repository,
                        onItemSelected = { selectedItemId = it }
                    )
                    AppTab.Updates -> UpdatesScreen()
                    AppTab.History -> HistoryScreen(repository = repository)
                    AppTab.Browse -> BrowseScreen()
                    AppTab.More -> MoreScreen(repository = repository)
                }
                selectedItemId?.let { itemId ->
                    ItemDetailScreen(
                        repository = repository,
                        itemId = itemId,
                        onDismiss = { selectedItemId = null }
                    )
                }
                editingItemId?.let { itemId ->
                    ItemEditScreen(
                        repository = repository,
                        itemId = itemId,
                        onDismiss = { editingItemId = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(
    repository: LibraryRepository,
    onItemSelected: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf(emptyList<LibraryItem>()) }
    var sortOrder by remember { mutableStateOf(repository.getSortOrder()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newAuthor by remember { mutableStateOf("") }
    val scope = remember { MainScope() }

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

        ExposedDropdownMenuBox(
            expanded = false,
            onExpandedChange = {},
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) {
            ExposedDropdownMenu(
                expanded = false,
                onDismissRequest = {}
            ) {
                LibrarySortOrder.values().forEach { order ->
                    DropdownMenuItem(
                        text = { Text(order.label) },
                        onClick = {
                            sortOrder = order
                            scope.launch {
                                repository.saveSortOrder(order)
                                items = repository.getSortedItems(order)
                            }
                        }
                    )
                }
            }
            TextField(
                value = sortOrder.label,
                onValueChange = {},
                label = { Text("Ordenar por") },
                readOnly = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Button(onClick = { showAddDialog = true }) {
            Text("Adicionar registo")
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
                        Text("🔍", fontSize = 18.sp)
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
                        editingItemId = item.id
                    }) {
                        Text("✎", fontSize = 18.sp)
                    }
                }
                Divider()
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

@Composable
private fun ItemDetailScreen(
    repository: LibraryRepository,
    itemId: String,
    onDismiss: () -> Unit
) {
    val item by remember { mutableStateOf(repository.getItemById(itemId)) }
    val scope = remember { MainScope() }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Detalhes do registo", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        item?.let { item ->
            Text(item.title, style = MaterialTheme.typography.titleLarge)
            Text(
                item.author.takeIf { it.isNotEmpty() } ?: "Sem autor",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(item.description.takeIf { it.isNotEmpty() } ?: "Sem descrição", style = MaterialTheme.typography.bodyMedium)
            Text(
                item.category.takeIf { it.isNotEmpty() } ?: "Sem categoria",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = {
                scope.launch {
                    repository.recordView(item)
                }
                onDismiss()
            }) {
                Text("Fechar e registar visualização")
            }
        } ?: run {
            Text("Registo não encontrado", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onDismiss) {
                Text("Fechar")
            }
        }
    }
}

@Composable
private fun ItemEditScreen(
    repository: LibraryRepository,
    itemId: String,
    onDismiss: () -> Unit
) {
    val item by remember { mutableStateOf(repository.getItemById(itemId)) }
    var editedTitle by remember { mutableStateOf(item?.title ?: "") }
    var editedAuthor by remember { mutableStateOf(item?.author ?: "") }
    val scope = remember { MainScope() }

    LaunchedEffect(item) {
        editedTitle = item?.title ?: ""
        editedAuthor = item?.author ?: ""
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Editar registo", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        item?.let { item ->
            OutlinedTextField(
                value = editedTitle,
                onValueChange = { editedTitle = it },
                label = { Text("Título") },
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            )
            OutlinedTextField(
                value = editedAuthor,
                onValueChange = { editedAuthor = it },
                label = { Text("Autor (opcional)") },
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancelar")
                }
                Button(onClick = {
                    if (editedTitle.isNotBlank()) {
                        scope.launch {
                            repository.editItem(
                                item.copy(
                                    title = editedTitle.trim(),
                                    author = editedAuthor.trim()
                                )
                            )
                        }
                        onDismiss()
                    }
                }) {
                    Text("Guardar")
                }
            }
        } ?: run {
            Text("Registo não encontrado", style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onDismiss) {
                Text("Fechar")
            }
        }
    }
}

@Composable
private fun UpdatesScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Atualizações", style = MaterialTheme.typography.headlineMedium)
        Text("Verifique aqui as atualizações disponíveis.", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun HistoryScreen(repository: LibraryRepository) {
    val history by remember { mutableStateOf(repository.getHistory()) }
    val scope = remember { MainScope() }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Histórico", style = MaterialTheme.typography.headlineMedium)

        LazyColumn(modifier = Modifier.weight(1f)) {
            items(history, key = { it.id }) { entry ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.itemTitle, style = MaterialTheme.typography.titleMedium)
                        Text("${entry.type} · ${entry.timestamp}", style = MaterialTheme.typography.bodySmall)
                        entry.details?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = {
                        scope.launch {
                            // Ação reservada para futuras interações com o histórico
                        }
                    }) {
                        Text("ℹ", fontSize = 18.sp)
                    }
                }
                Divider()
            }
        }
    }
}

@Composable
private fun BrowseScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Navegar", style = MaterialTheme.typography.headlineMedium)
        Text("Navegue por fontes e conteúdos disponíveis.", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun MoreScreen(repository: LibraryRepository) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Mais", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))
        Text("Definições locais", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = { /* Ações de definições futuras podem ser adicionadas aqui */ }) {
            Text("Gerir preferências")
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
