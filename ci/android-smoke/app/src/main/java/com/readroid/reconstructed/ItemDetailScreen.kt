package com.readroid.reconstructed

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

@Composable
fun ItemDetailScreen(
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
