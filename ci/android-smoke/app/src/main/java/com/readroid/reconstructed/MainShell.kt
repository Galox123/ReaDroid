package com.readroid.reconstructed

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

    var darkTheme by remember { mutableStateOf(repository.getDarkTheme()) }
    BackHandler(enabled = selectedItemId != null || editingItemId != null) {
        if (editingItemId != null) editingItemId = null else selectedItemId = null
    }

    MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    AppTab.values().forEach { tab ->
                        NavigationBarItem(
                            icon = { Text(tab.iconLabel, fontSize = 20.sp) },
                            label = { Text(tab.label) },
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab; selectedItemId = null; editingItemId = null }
                        )
                    }
                }
            }
        ) { padding ->
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                val editId = editingItemId
                val detailId = selectedItemId
                when {
                    editId != null -> ItemEditScreen(
                        repository = repository,
                        itemId = editId,
                        onDismiss = { editingItemId = null }
                    )
                    detailId != null -> ItemDetailScreen(
                        repository = repository,
                        itemId = detailId,
                        onDismiss = { selectedItemId = null },
                        onEdit = { editingItemId = it }
                    )
                    else -> when (selectedTab) {
                        AppTab.Library -> LibraryScreen(
                            repository = repository,
                            onItemSelected = { selectedItemId = it },
                            onItemEdit = { editingItemId = it }
                        )
                        AppTab.Updates -> UpdatesScreen()
                        AppTab.History -> HistoryScreen(repository = repository)
                        AppTab.Browse -> BrowseScreen()
                        AppTab.More -> MoreScreen(
                            repository = repository,
                            darkTheme = darkTheme,
                            onDarkThemeChanged = { enabled ->
                                repository.saveDarkTheme(enabled)
                                darkTheme = enabled
                            }
                        )
                    }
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
        Text("Sem fontes de atualizações configuradas.", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun HistoryScreen(repository: LibraryRepository) {
    val history by remember { mutableStateOf(repository.getHistory()) }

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

                }
                HorizontalDivider()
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
        Text("O catálogo externo não está configurado neste projeto local.", style = MaterialTheme.typography.bodyMedium)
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
        Spacer(modifier = Modifier.height(8.dp))
        SettingsScreen(repository, darkTheme, onDarkThemeChanged)
    }
}
