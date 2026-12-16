package com.readroid.generated

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private object SavedTitles {
    val KEY = stringPreferencesKey("saved_titles")
}

private fun Context.dataStore: androidx.datastore.preferences.core.PreferencesDataStore =
    androidx.datastore.preferences.PreferencesDataStoreHolder(context, "readroid_preferences").dataStore

private fun androidx.datastore.preferences.core.PreferencesDataStore.data: Flow<List<String>> =
    data.data.map { preferences -
        preferences[SavedTitles.KEY] ?: emptyList()
    }

fun <T> androidx.datastore.preferences.core.PreferencesDataStore.edit(block: Preferences.Editor.() -> Unit) = dataStore.edit(block)
