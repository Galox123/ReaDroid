package com.readroid.generated

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

fun <T> androidx.datastore.preferences.core.PreferencesDataStore.data: Flow<List<String>> = dataStore.data.map { preferences -
    preferences[ReadingCatalogScreen.SavedTitles.KEY] ?: emptyList()
}

fun <T> androidx.datastore.preferences.core.PreferencesDataStore.edit(block: Preferences.Editor.() -> Unit) = dataStore.edit(block)
fun <T> androidx.datastore.preferences.core.PreferencesDataStore.edit(block: Preferences.Editor.() -> Unit) = dataStore.edit(block)
