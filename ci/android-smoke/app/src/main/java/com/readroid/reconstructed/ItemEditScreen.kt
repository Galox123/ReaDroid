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
fun ItemEditScreen(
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
