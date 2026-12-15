package com.readroid.reconstructed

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
    var item by remember(itemId) { mutableStateOf(repository.getItemById(itemId)) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(itemId) {
        item?.let { repository.recordView(it) }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Detalhes do registo", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(16.dp))

        val current = item
        if (current != null) {
            Text(current.title, style = MaterialTheme.typography.titleLarge)
            Text(current.author.ifBlank { "Sem autor" }, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Text(current.description.ifBlank { "Sem descrição" })
            Text(current.category.ifBlank { "Sem categoria" })
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.Center) {
                IconButton(onClick = {
                    scope.launch {
                        repository.toggleFavorite(current.id)
                        item = repository.getItemById(current.id)
                    }
                }) {
                    Text(
                        text = if (current.isFavorite) "★" else "☆",
                        fontSize = 24.sp,
                        color = if (current.isFavorite) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = { onEdit(current.id) }) {
                    Text("Editar")
                }
                TextButton(onClick = onDismiss) { Text("Fechar") }
            }
        } else {
            Text("Registo não encontrado")
            Button(onClick = onDismiss) { Text("Fechar") }
        }
    }
}
