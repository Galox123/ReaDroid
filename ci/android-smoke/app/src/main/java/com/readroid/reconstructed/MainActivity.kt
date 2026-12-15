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
import org.json.JSONArray
import org.json.JSONObject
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
    private val prefs = context.getSharedPreferences("reconstructed_library", Context.MODE_PRIVATE)
    private val itemsKey = "library_items"

    fun getItems(): List<LibraryItem> {
        val raw = prefs.getString(itemsKey, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val obj = array.getJSONObject(index)
                LibraryItem(
                    id = obj.getString("id"),
                    title = obj.getString("title"),
                    author = obj.optString("author", ""),
                    addedAt = obj.optLong("addedAt", System.currentTimeMillis())
                )
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    suspend fun saveItems(items: List<LibraryItem>) {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("title", item.title)
            obj.put("author", item.author)
            obj.put("addedAt", item.addedAt)
            array.put(obj)
        }
        prefs.edit().putString(itemsKey, array.toString()).apply()
    }

    suspend fun addItem(item: LibraryItem) {
        val current = getItems()
        saveItems((current + item).distinctBy { it.id })
    }

    suspend fun removeItem(id: String) {
        val current = getItems()
        saveItems(current.filter { it.id != id })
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

    MaterialTheme {
        Scaffold(
            bottomBar = {
                androidx.compose.material3.NavigationBar {
                    AppTab.values().forEach { tab ->
                        androidx.compose.material3.NavigationBarItem(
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
    val scope = remember { MainScope() }

    LaunchedEffect(Unit) {
        items = repository.getItems()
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
                    IconButton(onClick = {
                        scope.launch {
                            repository.removeItem(item.id)
                            items = repository.getItems()
                        }
                    }) {
                        Text("✕", fontSize = 18.sp)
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
                                items = repository.getItems()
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
