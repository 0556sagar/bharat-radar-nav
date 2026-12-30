package com.bharatradarnav.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bharatDataStore: DataStore<Preferences> by preferencesDataStore(name = "bharat_radar_preferences")

class RecentSearchStore(context: Context) {
    private val store = context.applicationContext.bharatDataStore
    private val searchesKey = stringPreferencesKey("recent_searches")

    val recentSearches: Flow<List<String>> = store.data.map { preferences ->
        preferences[searchesKey].orEmpty().lineSequence()
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
            .take(8)
            .toList()
    }

    suspend fun record(value: String) {
        val clean = value.trim().replace('\n', ' ').take(120)
        if (clean.isBlank()) return
        store.edit { preferences ->
            val old = preferences[searchesKey].orEmpty().lineSequence()
                .map(String::trim).filter(String::isNotBlank).toList()
            preferences[searchesKey] = (listOf(clean) + old.filterNot { it.equals(clean, true) })
                .take(8).joinToString("\n")
        }
    }
}
