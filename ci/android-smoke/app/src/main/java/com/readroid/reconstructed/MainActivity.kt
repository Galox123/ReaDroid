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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.rememberCoroutineScope
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ReconstructedApp(context = this@MainActivity)
        }
    }
}

private data class LibraryItem(
    val id: String,
    val title: String,
    val author: String = "",
    val addedAt: Long = System.currentTimeMillis()
)

private class LibraryRepository(private val context: Context) {
    private val datastore = context.preferencesDataStore(name = "reconstructed_library")
    private val itemsKey = stringPreferencesKey("library_items")

    fun getItems(): Flow<List<LibraryItem>> = datastore.data.map { prefs ->
        val raw = prefs[itemsKey] ?: return@map emptyList()
        raw.split("\n").filter { it.isNotBlank() }.map { line ->
            val parts = line.split("\\|".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
            if (parts.size >= 4) {
                LibraryItem(parts[0], parts[1], parts[2], parts[3].toLongOrNull() ?: 0L)
            } else if (parts.size >= 2) {
                LibraryItem(parts[0], parts[1])
            } else {
                LibraryItem(UUID.randomUUID().toString(), line)
            }
        }
    }

    suspend fun saveItems(items: List<LibraryItem>) {
        val raw = items.joinToString("\n") { "${it.id}|${it.title}|${it.author}|${it.addedAt}" }
        datastore.edit { prefs -> prefs[itemsKey] = raw }
    }

    suspend fun addItem(item: LibraryItem) {
        val current = getItems().first()
        saveItems((current + item).distinctBy { it.id })
    }

    suspend fun removeItem(id: String) {
        val current = getItems().first()
        saveItems(current.filter { it.id != id })
    }
}

private enum class AppTab(
    val label: String,
    val icon: ImageVector
) {
    Library("Biblioteca", Icons.Default.LibraryBooks),
    Updates("Atualizações", Icons.Default.Update),
    History("Histórico", Icons.Default.History),
    Browse("Navegar", Icons.Default.Explore),
    More("Mais", Icons.Default.MoreHoriz)
}

@Composable
private fun ReconstructedApp(context: Context) {
    val repository = remember { LibraryRepository(context) }
    var selectedTab by remember { mutableStateOf(AppTab.Library) }

    MaterialTheme {
        Scaffold(
            bottomBar = {
                BottomNavigation {
                    AppTab.values().forEach { tab ->
                        BottomNavigationItem(
                            icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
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
                    AppTab.Library -> LibraryScreen(repository)
                    else -> UnimplementedScreen(selectedTab.label)
                }
            }
        }
    }
}

@Composable
private fun LibraryScreen(repository: LibraryRepository) {
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf(emptyList<LibraryItem>()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }
    var newAuthor by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        repository.getItems().collect { items = it }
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
                    IconButton(onClick = { scope.launch { repository.removeItem(item.id) } }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remover ${item.title}")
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
private fun UnimplementedScreen(feature: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Funcionalidade não implementada", style = MaterialTheme.typography.headlineMedium)
        Text("$feature ainda não foi implementada nesta reconstrução.", style = MaterialTheme.typography.bodyMedium)
        Text(
            "Funcionalidades globais ausentes: navegação por fontes, gestão de downloads, leitor, rastreio e definições.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
