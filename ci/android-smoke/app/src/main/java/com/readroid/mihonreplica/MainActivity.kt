package com.readroid.mihonreplica

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ReconstructedApp() }
    }
}

@Composable
fun ReconstructedApp() {
    var currentScreen by remember { mutableStateOf("HomeScreen") }
    MaterialTheme {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("ReaDroid Reconstruction", style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {

            Button(onClick = { currentScreen = "HomeScreen" }) {
                Text("HomeScreen")
            }
            Button(onClick = { currentScreen = "BrowseTab" }) {
                Text("BrowseTab")
            }
            Button(onClick = { currentScreen = "LibraryTab" }) {
                Text("LibraryTab")
            }
            Button(onClick = { currentScreen = "HistoryTab" }) {
                Text("HistoryTab")
            }
            Button(onClick = { currentScreen = "MoreTab" }) {
                Text("MoreTab")
            }
            Button(onClick = { currentScreen = "UpdatesTab" }) {
                Text("UpdatesTab")
            }
            Button(onClick = { currentScreen = "SettingsScreen" }) {
                Text("SettingsScreen")
            }
                }
            }
            HorizontalDivider()
            when (currentScreen) {
                "HomeScreen" -> HomeScreen()
"BrowseTab" -> BrowseTab()
"LibraryTab" -> LibraryTab()
"HistoryTab" -> HistoryTab()
"MoreTab" -> MoreTab()
"UpdatesTab" -> UpdatesTab()
"SettingsScreen" -> SettingsScreen()
                else -> HomeScreen()
            }
        }
    }
}


@Composable
fun HomeScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("HomeScreen", style = MaterialTheme.typography.headlineMedium)
        Text("Ecrã gerado pelo ReaDroid")
    }
}

@Composable
fun BrowseTab() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("BrowseTab", style = MaterialTheme.typography.headlineMedium)
        Text("Ecrã gerado pelo ReaDroid")
    }
}

@Composable
fun LibraryTab() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("LibraryTab", style = MaterialTheme.typography.headlineMedium)
        Text("Ecrã gerado pelo ReaDroid")
    }
}

@Composable
fun HistoryTab() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("HistoryTab", style = MaterialTheme.typography.headlineMedium)
        Text("Ecrã gerado pelo ReaDroid")
    }
}

@Composable
fun MoreTab() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("MoreTab", style = MaterialTheme.typography.headlineMedium)
        Text("Ecrã gerado pelo ReaDroid")
    }
}

@Composable
fun UpdatesTab() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("UpdatesTab", style = MaterialTheme.typography.headlineMedium)
        Text("Ecrã gerado pelo ReaDroid")
    }
}

@Composable
fun SettingsScreen() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("SettingsScreen", style = MaterialTheme.typography.headlineMedium)
        Text("Ecrã gerado pelo ReaDroid")
    }
}
