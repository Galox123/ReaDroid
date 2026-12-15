package com.readroid.reconstructed

import android.content.Intent
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
@Composable
fun ItemDetailScreen(
    repository: LibraryRepository,
    itemId: String,
    onDismiss: () -> Unit,
    onEdit: (String) -> Unit
) {
    val readroidContext = LocalContext.current
    val item by remember { mutableStateOf(repository.getItemById(itemId)) }
    val scope = rememberCoroutineScope()

    val editLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data ?: return@rememberLauncherForActivityResult
        val updatedId = data.getStringExtra("EDITED_ITEM_ID") ?: itemId
        val updatedItem = repository.getItemById(updatedId)
        if (updatedItem != null) {
            scope.launch {
                repository.editItem(updatedItem)
            }
        }
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                IconButton(onClick = {
                    scope.launch {
                        repository.toggleFavorite(item.id)
                    }
                }) {
                    Text(
                        text = if (item.isFavorite) "★" else "☆",
fontSize = 24.sp,
                        color = if (item.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = {
                    scope.launch {
                        repository.recordView(item)
                    }
                    onDismiss()
                }) {
                    Text("Fechar e registar visualização")
                }
                Button(onClick = {
val intent = Intent(readroidContext, ItemEditActivity::class.java).apply {
                        putExtra("ITEM_ID", item.id)
                    }
                    editLauncher.launch(intent)
                }) {
                    Text("Editar")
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
