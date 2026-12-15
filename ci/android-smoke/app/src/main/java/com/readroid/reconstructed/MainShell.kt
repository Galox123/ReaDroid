package com.readroid.reconstructed

import android.content.Context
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
fun ReconstructedApp(context: Context) {
    val repository = remember { LibraryRepository(context) }
    var selectedTab by remember { mutableStateOf(AppTab.Library) }
    var selectedItemId by remember { mutableStateOf<String?>(null) }
    var editingItemId by remember { mutableStateOf<String?>(null) }
    var darkTheme by remember { mutableStateOf(repository.isDarkTheme()) }

    MaterialTheme(
        colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()
    ) {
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
                    AppTab.More -> MoreScreen(
                        repository = repository,
                        darkTheme = darkTheme,
                        onDarkThemeChanged = { enabled ->
                            darkTheme = enabled
                            repository.saveDarkTheme(enabled)
                        }
                    )
                }
                selectedItemId?.let { itemId ->
                    ItemDetailScreen(
                        repository = repository,
                        itemId = itemId,
                        onDismiss = { selectedItemId = null },
                        onEdit = { editingItemId = it }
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
    val scope = rememberCoroutineScope()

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
private fun MoreScreen(
    repository: LibraryRepository,
    darkTheme: Boolean,
    onDarkThemeChanged: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("Mais", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))
        Text("Definições locais", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        SettingsScreen(repository = repository, darkTheme = darkTheme, onDarkThemeChanged = onDarkThemeChanged)
    }
}
