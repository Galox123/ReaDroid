package com.readroid.generated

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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.preferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ReadingCatalogApp() }
    }
}

@Composable
fun ReadingCatalogApp() {
    val context = LocalContext.current
    val dataStore = context.dataStore
    val titles by dataStore.data.collectAsState(initial = emptyList<String>())
    MaterialTheme {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("Catálogo de Leitura", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(16.dp))
            ReadingCatalogEditor(dataStore, titles)
            Spacer(Modifier.height(16.dp))
            ReadingCatalogList(titles)
        }
    }
}

@Composable
fun ReadingCatalogEditor(dataStore: androidx.datastore.preferences.core.PreferencesDataStore, titles: List<String>) {
    var title by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Título") },
            modifier = Modifier.fillMaxWidth(),
            contentDescription = "Novo título"
        )
        Button(
            onClick = {
                val trimmed = title.trim()
                if (trimmed.isNotEmpty()) {
                    scope.launch {
                        val updated = titles + trimmed
                        dataStore.edit { settings ->
                            settings[SavedTitles.KEY] = updated
                        }
                    }
                    title = ""
                }
            },
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("Guardar título")
        }
    }
}

@Composable
fun ReadingCatalogList(titles: List<String>) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(titles) { title ->
            Card(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Text(text = title, modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private object SavedTitles {
    const val DATASTORE_NAME = "reading_catalog_preferences"
    val KEY = stringPreferencesKey("saved_titles")
}

private fun Context.dataStore: androidx.datastore.preferences.core.PreferencesDataStore =
    preferencesDataStore(name = SavedTitles.DATASTORE_NAME)

private fun androidx.datastore.preferences.core.PreferencesDataStore.data: kotlinx.coroutines.flow.Flow<List<String>> =
    data.map { preferences -
        preferences[SavedTitles.KEY] ?: emptyList()
    }

private fun <T> androidx.datastore.preferences.core.PreferencesDataStore.edit(block: Preferences.Editor.() -> Unit) = dataStore.edit(block)
